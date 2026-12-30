package com.sena.goldenbooking.reservasdeportivas.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.sena.goldenbooking.compartido.exception.AccesoDenegadoException;
import com.sena.goldenbooking.reservasdeportivas.dto.ReservaDeporteDto;
import com.sena.goldenbooking.reservasdeportivas.service.ReservaDeporteService;
import com.sena.goldenbooking.usuarios.service.UsuarioService;

/** Recepción gestiona las reservas de los clientes, pero no las suyas. */
class ReservaDeporteRecepcionTest {

    private ReservaDeporteService service;
    private ReservaDeporteController controller;

    @BeforeEach
    void setUp() {
        service = mock(ReservaDeporteService.class);
        UsuarioService usuarios = mock(UsuarioService.class);
        when(usuarios.obtenerDocumentoPorUsername("persona")).thenReturn("1000");
        controller = new ReservaDeporteController(service, usuarios);
    }

    private static Authentication con(String rol) {
        return new UsernamePasswordAuthenticationToken("persona", null, List.of(new SimpleGrantedAuthority(rol)));
    }

    private static ReservaDeporteDto para(String documento) {
        ReservaDeporteDto dto = new ReservaDeporteDto();
        dto.setDocUsuario(documento);
        return dto;
    }

    @Test
    void recepcionRegistraYConfirmaANombreDeUnCliente() {
        ReservaDeporteDto dto = para("52123456");

        assertEquals(201, controller.crear(dto, true, con("ROL_RECEPCION")).getStatusCode().value());

        assertEquals("52123456", dto.getDocUsuario());
        verify(service).crear(dto, true, true);
    }

    @Test
    void recepcionNoReservaASuNombre() {
        assertThrows(AccesoDenegadoException.class, () -> controller.crear(para("1000"), true, con("ROL_RECEPCION")));
        verify(service, never()).crear(any(), anyBoolean(), anyBoolean());
    }

    @Test
    void recepcionApruebaYElClienteNo() {
        controller.confirmar("r1", con("ROL_RECEPCION"));
        verify(service).confirmar("r1");
        assertThrows(AccesoDenegadoException.class, () -> controller.confirmar("r2", con("ROL_CLIENTE")));
    }

    @Test
    void recepcionCancelaComoPersonalDelClub() {
        controller.cancelar("r1", null, con("ROL_RECEPCION"));
        verify(service).cancelar("r1", "1000", true, null);
    }
}
