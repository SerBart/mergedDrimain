package drimer.drimain.service;

import drimer.drimain.model.EnergyReading;
import drimer.drimain.model.Maszyna;
import drimer.drimain.repository.DzialRepository;
import drimer.drimain.repository.EnergyReadingRepository;
import drimer.drimain.repository.MaszynaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnergyServiceHiddenMachinesTest {
    @Test
    void hidesRetiredMachineFromCatalogButKeepsHistoricalReadings() {
        EnergyReadingRepository readings = mock(EnergyReadingRepository.class);
        MaszynaRepository machines = mock(MaszynaRepository.class);
        EnergyService service = new EnergyService(readings, machines, mock(DzialRepository.class));
        ReflectionTestUtils.setField(service, "hiddenMachineIds", " 160 ");

        Maszyna retired = machine(160L, "Cały dział");
        EnergyReading oldReading = reading(retired, "3.0");
        EnergyReading newReading = reading(machine(206L, "Konfekcja 2"), "2.0");
        when(readings.findByRecordedAtBetweenOrderByRecordedAtAsc(any(), any()))
                .thenReturn(List.of(oldReading, newReading));
        when(readings.findByMaszyna_IdAndRecordedAtBetweenOrderByRecordedAtAsc(eq(160L), any(), any()))
                .thenReturn(List.of(oldReading));
        when(machines.findById(160L)).thenReturn(Optional.of(retired));

        var overview = service.overview(7);
        assertThat(overview.getMachines()).extracting("maszynaId").containsExactly(206L);
        assertThat(overview.getPeakPower1hKw()).isEqualByComparingTo("3.0");
        assertThat(service.history(160L, 7, 1)).hasSize(1);
        assertThat(service.overview(EnergyScopeType.MASZYNA, null, 160L, 7).getMachines())
                .extracting("maszynaId").containsExactly(160L);
    }

    private static Maszyna machine(long id, String name) {
        Maszyna machine = new Maszyna();
        machine.setId(id);
        machine.setNazwa(name);
        return machine;
    }

    private static EnergyReading reading(Maszyna machine, String power) {
        EnergyReading reading = new EnergyReading();
        reading.setMaszyna(machine);
        reading.setDeviceId("test-" + machine.getId());
        reading.setRecordedAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        reading.setPowerKw(new BigDecimal(power));
        reading.setEnergyKwhTotal(new BigDecimal("100"));
        return reading;
    }
}
