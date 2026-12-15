import struct
import unittest
from unittest.mock import Mock, patch

import energy_reader as reader


def float_registers(value):
    return list(struct.unpack(">HH", struct.pack(">f", value)))


class AdditionalNr32MetersTest(unittest.TestCase):
    def test_machine_206_uses_old_meter_profile_and_new_machine_id(self):
        profile = {
            "name": "old-meter", "reg_fn": "holding", "reg_voltage_idx": 10,
            "reg_current_idx": 20, "reg_power_idx": 30,
            "reg_energy_total_idx": 40, "power_divider": 1000,
        }
        values = {10: 230.0, 20: 2.0, 30: 1500.0, 40: 123.0}
        meter = reader.EnergyMeterReader.__new__(reader.EnergyMeterReader)
        meter.read_registers = Mock(side_effect=lambda start_addr, **kwargs: float_registers(values[start_addr]))
        with patch.object(reader, "NR32_SLAVE_IDS_RAW", "3,4,5,6,7"), \
             patch.dict(reader.METER_PROFILE_CANDIDATES, {160: [profile]}), \
             patch.object(reader, "MODBUS_AVAILABLE", True), \
             patch.object(reader, "DEMO_MODE", False), \
             patch.object(reader.requests, "post", return_value=Mock(status_code=201)) as post:
            self.assertIs(reader._profiles_for_target(206, 1), reader.METER_PROFILE_CANDIDATES[160])
            data = meter.read_energy_data(206, 1)
            self.assertEqual(data["powerKw"], 1.5)
            self.assertTrue(all(call.kwargs["slave_id"] == 1 for call in meter.read_registers.call_args_list))
            self.assertTrue(meter.send_to_api(data, 206, 1))
            self.assertEqual(post.call_args.kwargs["json"]["maszynaId"], 206)

    def test_targets_select_nr32_profile_without_changing_existing_meters(self):
        targets = reader._parse_meter_targets(
            "160:1,181:2,204:3,26:4,205:5,1:6,27:7"
        )
        with patch.object(reader, "NR32_SLAVE_IDS_RAW", "3,4,5,6,7"):
            self.assertIs(reader._profiles_for_target(160, 1), reader.METER_PROFILE_CANDIDATES[160])
            self.assertIs(reader._profiles_for_target(181, 2), reader.METER_PROFILE_CANDIDATES[181])
            for target in targets[2:]:
                with self.subTest(slave_id=target.slave_id):
                    self.assertIs(
                        reader._profiles_for_target(target.machine_id, target.slave_id),
                        reader.METER_PROFILE_CANDIDATES[181],
                    )

    def test_read_and_send_use_the_target_address_and_machine_id(self):
        profile = {
            "name": "test-nr32", "reg_fn": "input", "reg_voltage_idx": 10,
            "reg_current_idx": 20, "reg_power_idx": 30,
            "reg_energy_total_idx": 40, "power_divider": 1000,
        }
        values = {10: 230.0, 20: 2.0, 30: 1500.0, 40: 123.0}
        meter = reader.EnergyMeterReader.__new__(reader.EnergyMeterReader)
        meter.read_registers = Mock(side_effect=lambda start_addr, **kwargs: float_registers(values[start_addr]))
        response = Mock(status_code=201)

        with patch.object(reader, "NR32_SLAVE_IDS_RAW", "3,4,5,6,7"), \
             patch.dict(reader.METER_PROFILE_CANDIDATES, {181: [profile]}), \
             patch.object(reader, "MODBUS_AVAILABLE", True), \
             patch.object(reader, "DEMO_MODE", False), \
             patch.object(reader.requests, "post", return_value=response) as post:
            for machine_id, slave_id in [(204, 3), (26, 4), (205, 5), (1, 6), (27, 7)]:
                with self.subTest(slave_id=slave_id):
                    meter.read_registers.reset_mock()
                    data = meter.read_energy_data(machine_id, slave_id)
                    self.assertEqual(data, {"voltageV": 230.0, "currentA": 2.0,
                                            "powerKw": 1.5, "energyKwhTotal": 123.0})
                    self.assertEqual(meter.read_registers.call_count, 4)
                    for call in meter.read_registers.call_args_list:
                        self.assertEqual(call.kwargs["slave_id"], slave_id)
                        self.assertEqual(call.kwargs["reg_fn"], "input")
                    self.assertTrue(meter.send_to_api(data, machine_id, slave_id))
                    payload = post.call_args.kwargs["json"]
                    self.assertEqual(payload["maszynaId"], machine_id)
                    self.assertIn(f"-m{machine_id}-s{slave_id}", payload["deviceId"])


if __name__ == "__main__":
    unittest.main()
