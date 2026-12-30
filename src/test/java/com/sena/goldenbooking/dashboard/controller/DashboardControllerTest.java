package com.sena.goldenbooking.dashboard.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.sena.goldenbooking.dashboard.dto.DashboardDto;
import com.sena.goldenbooking.dashboard.dto.IndicadoresDto;
import com.sena.goldenbooking.dashboard.service.DashboardService;

/** Recepción recibe el panel del día sin los ingresos del club. */
class DashboardControllerTest {

    private static IndicadoresDto pedirComo(String rol) {
        DashboardService service = mock(DashboardService.class);
        when(service.generar(14)).thenReturn(new DashboardDto(null, null, 14,
                new IndicadoresDto(1, 2, 3, 4, 5, 6, 7, 8, 9, 1500000.0, 1200000.0, 10),
                List.of(), List.of(), List.of(), List.of(), List.of()));
        return new DashboardController(service).resumen(14, new UsernamePasswordAuthenticationToken(
                "persona", null, List.of(new SimpleGrantedAuthority(rol)))).getBody().indicadores();
    }

    @Test
    void elAdministradorVeLosIngresos() {
        assertEquals(1500000.0, pedirComo("ROL_ADMIN").ingresosMes());
    }

    @Test
    void recepcionVeElDiaPeroNoLosIngresos() {
        IndicadoresDto i = pedirComo("ROL_RECEPCION");

        assertNull(i.ingresosMes());
        assertNull(i.ingresosMesAnterior());
        assertEquals(new IndicadoresDto(1, 2, 3, 4, 5, 6, 7, 8, 9, null, null, 10), i);
    }
}
