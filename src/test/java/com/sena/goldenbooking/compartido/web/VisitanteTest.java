package com.sena.goldenbooking.compartido.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

class VisitanteTest {

    private static Visitante con(String ciudad, String pais, String agente) {
        MockHttpServletRequest peticion = new MockHttpServletRequest();
        if (ciudad != null) peticion.addParameter("ciudad", ciudad);
        if (pais != null) peticion.addParameter("pais", pais);
        if (agente != null) peticion.addHeader("User-Agent", agente);
        return Visitante.de(peticion);
    }

    @Test
    void elLugarSeLeeEnEspanolYConTildes() {
        assertThat(con("Bogot%C3%A1", "CO", null).lugar()).isEqualTo("Cerca de Bogotá, Colombia");
        assertThat(con("Bogotá", "CO", null).lugar()).isEqualTo("Cerca de Bogotá, Colombia");
        assertThat(con("San%20Jos%C3%A9%20del%20Guaviare", "CO", null).lugar()).isEqualTo("Cerca de San José del Guaviare, Colombia");
        assertThat(con("New York", "US", null).lugar()).isEqualTo("Cerca de New York, Estados Unidos");
        assertThat(con(null, "CO", null).lugar()).isEqualTo("Colombia");
        assertThat(con("Cali", null, null).lugar()).isEqualTo("Cerca de Cali");
    }

    @Test
    void loQueNoPareceUnLugarSeDescarta() {
        assertThat(con("<a href='http://malo.com'>", "CO", null).lugar()).isEqualTo("Colombia");
        assertThat(con("%3Cb%3E", "c0", null).lugar()).isNull();
        assertThat(con("%zz", null, null).lugar()).isNull();
        assertThat(con("a".repeat(200), null, null).lugar()).isNull();
        assertThat(con(null, null, null)).isEqualTo(new Visitante(null, null));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Safari/537.36            | Chrome en Windows
            Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Safari/537.36 Edg/143.0  | Edge en Windows
            Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Safari/537.36 OPR/125.0  | Opera en Windows
            Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Mobile Safari/537.36            | Chrome en Android
            Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/29.0 Chrome/136.0 Safari/537.36 | Samsung Internet en Android
            Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Mobile/15E148 Safari/604.1 | Safari en iPhone
            Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/143.0 Mobile/15E148 Safari/604.1  | Chrome en iPhone
            Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15  | Safari en Mac
            Mozilla/5.0 (X11; Linux x86_64; rv:146.0) Gecko/20100101 Firefox/146.0                                                 | Firefox en Linux
            curl/8.5.0                                                                                                             |
            """)
    void elDispositivoSeDiceEnPalabras(String agente, String esperado) {
        assertThat(con(null, null, agente).dispositivo()).isEqualTo(esperado);
    }
}
