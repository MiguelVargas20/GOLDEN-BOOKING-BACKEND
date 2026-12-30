package com.sena.goldenbooking.reservas.model;

/** Quién canceló una reserva (se muestra en el historial y en los paneles). */
public enum CanceladaPor {
    CLIENTE,
    /** El club: administrador o recepción (el historial dice cuál de los dos). */
    ADMINISTRADOR,
    /** Vencida: seguía PENDIENTE cuando llegó su fecha (nadie la aprobó a tiempo). */
    SISTEMA
}
