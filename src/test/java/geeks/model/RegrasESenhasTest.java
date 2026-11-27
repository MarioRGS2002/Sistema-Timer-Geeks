package geeks.model;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sem banco: leitura das propriedades de Regras (B8) e hash das senhas (B1/B2). */
class RegrasESenhasTest {
    private static final String CHAVE = "geeks.teste.regra";

    @AfterEach
    void limpar() {
        System.clearProperty(CHAVE);
    }

    @Test
    void inteiroValidoInvalidoEForaDaFaixa() {
        assertEquals(60, Regras.inteiro(CHAVE, 60, 0, 100));
        System.setProperty(CHAVE, "45");
        assertEquals(45, Regras.inteiro(CHAVE, 60, 0, 100));
        System.setProperty(CHAVE, "abc");
        assertEquals(60, Regras.inteiro(CHAVE, 60, 0, 100));
        System.setProperty(CHAVE, "-5");
        assertEquals(60, Regras.inteiro(CHAVE, 60, 0, 100));
        System.setProperty(CHAVE, "101");
        assertEquals(60, Regras.inteiro(CHAVE, 60, 0, 100));
    }

    @Test
    void decimalInvalidoNaoDerrubaOSistema() {
        System.setProperty(CHAVE, "abc");
        assertEquals(new BigDecimal("50.00"), Regras.decimal(CHAVE, "50.00", "0.00", "100.00"));
        System.setProperty(CHAVE, "500");
        assertEquals(new BigDecimal("50.00"), Regras.decimal(CHAVE, "50.00", "0.00", "100.00"));
        System.setProperty(CHAVE, "30,5");
        assertEquals(new BigDecimal("30.50"), Regras.decimal(CHAVE, "50.00", "0.00", "100.00"));
    }

    @Test
    void categoriaPeloNomeDoTipo() {
        assertEquals(TipoDispositivo.PC, TipoDispositivo.doNome("Laptops"), "'ps' dentro de outra palavra não é PlayStation");
        assertEquals(TipoDispositivo.PLAYSTATION, TipoDispositivo.doNome("PS5"));
        assertEquals(TipoDispositivo.PLAYSTATION, TipoDispositivo.doNome("PS 4"));
        assertEquals(TipoDispositivo.PLAYSTATION, TipoDispositivo.doNome("Playstation 5"));
        assertEquals(TipoDispositivo.SWITCH, TipoDispositivo.doNome("Nintendo Switch"));
        assertEquals(TipoDispositivo.XADREZ, TipoDispositivo.doNome("Xadrez"));
        assertEquals(TipoDispositivo.PC, TipoDispositivo.doNome("Simulador"));
    }

    @Test
    void tipoDesconhecidoTemPrecoProprio() {
        TipoEquipamento sim = TipoEquipamento.doBanco(9, "Simulador", new BigDecimal("30.00"));
        TipoEquipamento pc = TipoEquipamento.doBanco(1, "PC", new BigDecimal("10.00"));
        assertEquals(TipoDispositivo.PC, sim.categoria(), "só o ícone é o do PC");
        assertEquals(new BigDecimal("10.00"), pc.valorHora(), "o preço do PC não é sobrescrito");
        assertEquals(new BigDecimal("30.00"), new Dispositivo(5, "SIM01", sim).getValorHora());
    }

    @Test
    void violacaoDeRegraDoBancoViraRegraNegocioEFalhaDeRedeViraErroBanco() {
        RuntimeException cpf = geeks.dados.ErroBanco.traduzir(new java.sql.SQLIntegrityConstraintViolationException(
                "Duplicate entry '11144477735' for key 'cliente.uq_cliente_cpf'"));
        assertTrue(cpf instanceof RegraNegocioException);
        assertEquals("Já existe um cliente cadastrado com esse CPF.", cpf.getMessage());
        RuntimeException rede = geeks.dados.ErroBanco.traduzir(new java.sql.SQLException("Communications link failure", "08S01"));
        assertTrue(rede instanceof geeks.dados.ErroBanco);
    }

    @Test
    void relogioFixoPermiteTestarRegrasDeData() {
        try {
            Relogio.usar(java.time.Clock.fixed(java.time.Instant.parse("2030-03-15T12:00:00Z"), java.time.ZoneOffset.UTC));
            Cliente faz18Amanha = new Cliente(1, "Bia", java.time.LocalDate.of(2012, 3, 16), "", "", "");
            assertTrue(faz18Amanha.isMenor());
            assertEquals(5, new GeeksModel.ClubeVencendo(faz18Amanha, java.time.LocalDate.of(2030, 3, 20)).diasParaVencer());
        } finally {
            Relogio.doSistema();
        }
    }

    @Test
    void hashFalsoTemOMesmoCustoDosHashesReais() {
        assertEquals(Senhas.CUSTO, Senhas.custoDe(Senhas.HASH_FALSO));
        assertEquals(Senhas.CUSTO, Senhas.custoDe(Senhas.gerarHash("abc12345".toCharArray())));
    }

    @Test
    void confereSenha() {
        String h = Senhas.gerarHash("abc12345".toCharArray());
        assertTrue(Senhas.confere("abc12345".toCharArray(), h));
        assertFalse(Senhas.confere("errada".toCharArray(), h));
        assertFalse(Senhas.confere("abc12345".toCharArray(), "hash-invalido"));
    }
}
