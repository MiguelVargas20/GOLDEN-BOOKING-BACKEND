package com.sena.goldenbooking.reservashoteleras.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.sena.goldenbooking.reservas.model.EstadoReserva;
import com.sena.goldenbooking.reservas.model.MiembroReserva;
import com.sena.goldenbooking.reservashoteleras.dto.RangoOcupadoDto;
import com.sena.goldenbooking.reservashoteleras.dto.ReservaHotelDto;

public interface ReservaHotelService {

    /**
     * Crea la reserva (valida cliente, fechas, mantenimiento y solapamiento).
     * Queda PENDIENTE, salvo que la registre un ADMIN a nombre del cliente
     * (recepción) con confirmarDeInmediato: entonces queda CONFIRMADA y el
     * cliente recibe solo el correo de confirmación.
     */
    ReservaHotelDto crear(ReservaHotelDto dto, boolean registradaPorAdmin, boolean confirmarDeInmediato);

    /** Reserva hecha por el propio cliente: queda PENDIENTE. */
    default ReservaHotelDto crear(ReservaHotelDto dto) {
        return crear(dto, false, false);
    }

    /** Listado del admin (con nombre y correo del cliente), filtrable por estado. */
    Page<ReservaHotelDto> listarAdmin(EstadoReserva estado, Pageable pageable);

    /** Cantidad de reservas por estado, para los indicadores del panel del admin. */
    Map<EstadoReserva, Long> resumenPorEstado();

    /** Solo el dueño de la reserva o un ADMIN (protección IDOR). */
    ReservaHotelDto obtenerPorId(String id, String docUsuarioSolicitante, boolean esPersonal);

    List<ReservaHotelDto> obtenerPorReserva(String idReserva, String docUsuarioSolicitante, boolean esPersonal);

    /** Sin campos editables por ahora (fechas y precio no se cambian sin revalidar disponibilidad). */
    ReservaHotelDto actualizar(String id, ReservaHotelDto dto, String docUsuarioSolicitante, boolean esPersonal);

    /**
     * Cancela la reserva. El CLIENTE solo la suya y con 24 h de anticipación;
     * el ADMIN cualquiera, con motivo obligatorio que se envía al cliente.
     */
    ReservaHotelDto cancelar(String id, String docUsuarioSolicitante, boolean esPersonal, String motivo);

    /**
     * Cambia las fechas sin cancelar la reserva. Mismas reglas que al crear
     * (horarios del hotel, sin cruces) y recalcula noches y precio. El CLIENTE
     * solo la suya, con 24 h de anticipación; si ya estaba aprobada vuelve a
     * quedar PENDIENTE. El ADMIN puede reprogramar cualquiera y se avisa al cliente.
     */
    ReservaHotelDto reprogramar(String id, LocalDateTime checkIn, LocalDateTime checkOut, String docUsuarioSolicitante, boolean esPersonal);

    /** Reemplaza los acompañantes (dueño o ADMIN; reservas pendientes o confirmadas; respeta la capacidad). */
    ReservaHotelDto actualizarMiembros(String id, List<MiembroReserva> miembros, String docUsuarioSolicitante, boolean esPersonal);

    /** Reservas del usuario autenticado (más recientes primero). */
    List<ReservaHotelDto> obtenerPorUsuario(String docUsuario);

    /** ADMIN aprueba una reserva PENDIENTE → CONFIRMADA y se avisa al cliente por correo (con .ics). */
    ReservaHotelDto confirmar(String id);

    List<RangoOcupadoDto> obtenerFechasOcupadas(String idHabitacion);
}
