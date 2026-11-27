package geeks.model;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sem banco: CPF, data de nascimento, idade e responsável (regras do cadastro). */
class ClienteRegrasTest {
    private static final String CPF_OK = "111.444.777-35";
    private static final String CPF_RESP = "529.982.247-25";

    @BeforeEach
    void fixarData() {
        Relogio.usar(Clock.fixed(Instant.parse("2026-06-10T15:00:00Z"), ZoneOffset.UTC));
    }

    @AfterEach
    void voltar() {
        Relogio.doSistema();
    }

    @Test
    void cpf() {
        assertTrue(Cpf.valido(CPF_OK));
        assertTrue(Cpf.valido("11144477735"));
        assertFalse(Cpf.valido("111.444.777-36"), "verificador errado");
        assertFalse(Cpf.valido("111.111.111-11"), "todos iguais");
        assertFalse(Cpf.valido("1234"));
        assertFalse(Cpf.valido(null));
        assertEquals("11144477735", Cpf.numeros(CPF_OK));
    }

    @Test
    void data() {
        assertEquals(LocalDate.of(2010, 3, 15), ClienteService.lerData("15/03/2010"));
        assertEquals(LocalDate.of(2010, 3, 15), ClienteService.lerData("15032010"));
        assertEquals(LocalDate.of(2010, 3, 5), ClienteService.lerData("5/3/2010"));
        assertNull(ClienteService.lerData("31/02/2010"));
        assertNull(ClienteService.lerData("2010-03-15"));
    }

    @Test
    void adultoSemResponsavel() {
        ClienteService.DadosCliente d = ClienteService.validar(" Ana ", "10/06/2008", "(11) 98888-7777", CPF_OK,
                "", "", "", "");
        assertEquals("Ana", d.nome());
        assertFalse(d.temResponsavel());
    }

    @Test
    void menorPrecisaDeResponsavelValido() {
        // faz 18 anos amanhã (11/06/2026): ainda é menor
        assertThrows(IllegalArgumentException.class, () -> ClienteService.validar("Bia", "11/06/2008", "", CPF_OK,
                "", "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> ClienteService.validar("Bia", "11/06/2008", "", CPF_OK,
                "Mãe", "123", "", ""), "CPF do responsável inválido");
        assertThrows(IllegalArgumentException.class, () -> ClienteService.validar("Bia", "11/06/2008", "", CPF_OK,
                "Mãe", CPF_OK, "", ""), "mesmo CPF do cliente");
        assertDoesNotThrow(() -> ClienteService.validar("Bia", "11/06/2008", "", CPF_OK, "Mãe", CPF_RESP, "", "mãe"));
    }

    @Test
    void nascimentoNoFuturoOuTelefoneCurto() {
        assertThrows(IllegalArgumentException.class, () -> ClienteService.validar("Ana", "11/06/2026", "", CPF_OK,
                "", "", "", ""));
        assertThrows(IllegalArgumentException.class, () -> ClienteService.validar("Ana", "10/06/2000", "1234", CPF_OK,
                "", "", "", ""));
    }
}
