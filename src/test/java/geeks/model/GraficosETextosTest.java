package geeks.model;

import geeks.dados.PrecoDAO;
import geeks.dados.RelatorioDAO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Sem banco: textos em português, gráficos de linhas do Faturamento, histórico de preços e cadastro sem CPF. */
class GraficosETextosTest {

    @Test
    void textosEmPortuguesSemDependerDoIdiomaDoJava() {
        assertEquals("R$ 0,00", Textos.moeda(BigDecimal.ZERO));
        assertEquals("R$ 1.234,50", Textos.moeda(new BigDecimal("1234.5")));
        assertEquals("R$ 1.000.000,00", Textos.moeda(new BigDecimal("1000000")));
        assertEquals("-R$ 10,05", Textos.moeda(new BigDecimal("-10.049")));
        LocalDate d = LocalDate.of(2026, 12, 2);
        assertEquals("Quarta-feira, 2 de dezembro", Textos.dataExtenso(d));
        assertEquals("Qua, 2 de dez", Textos.dataCurta(d));
        assertEquals("02/12/2026", Textos.data(d));
        assertEquals("1,5", Textos.decimal1(1.5));
        assertEquals("3", Textos.decimal1(3.0));
        assertEquals("-0,5", Textos.decimal1(-0.5));
        assertEquals("12.345", Textos.inteiro(12345));
    }

    private static RelatorioDAO.SessaoUso sessao(int id, String equip, String ini, int minutos) {
        LocalDateTime i = LocalDateTime.parse(ini);
        return new RelatorioDAO.SessaoUso(id, equip, i, i.plusMinutes(minutos));
    }

    @Test
    void graficosDaSemana() {
        LocalDate segunda = LocalDate.of(2026, 11, 30);
        List<RelatorioDAO.SessaoUso> sessoes = List.of(
                sessao(1, "PC01", "2026-11-30T10:00", 90),
                sessao(2, "PC01", "2026-12-01T14:00", 60),
                sessao(3, "PS5", "2026-12-01T14:30", 30));
        List<RelatorioDAO.Jogador> jogadores = List.of(
                new RelatorioDAO.Jogador(1, 7, "Ana"), new RelatorioDAO.Jogador(2, 7, "Ana"),
                new RelatorioDAO.Jogador(3, 8, "Bia"), new RelatorioDAO.Jogador(3, 9, "Caio"));
        RelatoriosModel.Graficos g = RelatoriosModel.montarGraficos(PeriodoFaturamento.SEMANA, segunda, sessoes, jogadores,
                LocalDateTime.parse("2026-12-02T15:00"));

        DadosGrafico uso = g.usoEquipamentos();
        assertEquals(7, uso.rotulos().size());
        assertEquals("Seg", uso.rotulos().get(0));
        assertEquals("PC01", uso.series().get(0).nome(), "a mais usada vem primeiro");
        assertEquals(List.of(1.5, 1.0, 0.0), uso.series().get(0).valores().subList(0, 3));
        assertNull(uso.series().get(0).valores().get(3), "quinta ainda não chegou");
        assertEquals(0.5, uso.series().get(1).valores().get(1));

        DadosGrafico pico = g.horariosPico();
        int h14 = pico.rotulos().indexOf("14h");
        assertEquals(2.0, pico.series().get(0).valores().get(h14), "duas sessões começaram às 14h");
        assertEquals(3.0, pico.series().get(1).valores().get(h14), "três jogadores às 14h");

        DadosGrafico cli = g.clientes();
        assertEquals("Clientes atendidos", cli.series().get(0).nome());
        assertEquals(1.0, cli.series().get(0).valores().get(0));
        assertEquals(3.0, cli.series().get(0).valores().get(1));
        assertEquals("Ana", cli.series().get(1).nome(), "a mais frequente");
        assertTrue(cli.series().size() <= RelatoriosModel.LINHAS);
    }

    @Test
    void graficosVaziosNaoQuebram() {
        RelatoriosModel.Graficos g = RelatoriosModel.montarGraficos(PeriodoFaturamento.DIA, LocalDate.of(2026, 12, 2),
                List.of(), List.of(), LocalDateTime.parse("2026-12-02T15:00"));
        assertTrue(g.usoEquipamentos().vazio());
        assertTrue(g.horariosPico().vazio());
        assertTrue(g.clientes().vazio());
    }

    private static PrecoDAO.Registro preco(String item, String valor, String quando, String quem) {
        return new PrecoDAO.Registro(item, PrecoDAO.HORA, new BigDecimal(valor), LocalDateTime.parse(quando), quem);
    }

    @Test
    void historicoDePrecosDoMes() {
        List<PrecoDAO.Registro> r = List.of(
                preco("PC", "10.00", "2026-11-20T09:00", null),
                preco("PlayStation", "10.00", "2026-11-20T09:00", null),
                preco("PC", "12.00", "2026-12-01T18:00", "Gerente"));
        LojaModel.HistoricoPrecos h = LojaModel.montarHistorico(PeriodoPreco.MES, LocalDate.of(2026, 12, 2), r,
                List.of("PC", "PlayStation"), LocalDate.of(2026, 12, 2));
        assertEquals("Dezembro de 2026", h.titulo());
        DadosGrafico g = h.grafico();
        assertEquals(31, g.rotulos().size());
        assertEquals(Arrays.asList(12.0, 12.0, null), g.series().get(0).valores().subList(0, 3), "vale do dia 1 em diante");
        assertEquals(10.0, g.series().get(1).valores().get(1));
        assertEquals(1, h.mudancas().size(), "só a mudança de dezembro");
        LojaModel.MudancaPreco m = h.mudancas().get(0);
        assertEquals(new BigDecimal("10.00"), m.de());
        assertEquals(new BigDecimal("12.00"), m.para());
        assertEquals("Gerente", m.quem());

        LojaModel.HistoricoPrecos novembro = LojaModel.montarHistorico(PeriodoPreco.MES, LocalDate.of(2026, 11, 5), r,
                List.of("PC", "PlayStation"), LocalDate.of(2026, 12, 2));
        assertNull(novembro.grafico().series().get(0).valores().get(0), "antes do primeiro registro não há preço");
        assertEquals(10.0, novembro.grafico().series().get(0).valores().get(29));
        assertEquals("preço inicial", novembro.mudancas().get(novembro.mudancas().size() - 1).quem());

        LojaModel.HistoricoPrecos ano = LojaModel.montarHistorico(PeriodoPreco.ANO, LocalDate.of(2026, 6, 1), r,
                List.of("PC"), LocalDate.of(2026, 12, 2));
        assertEquals(12, ano.grafico().rotulos().size());
        assertEquals("Dez", ano.grafico().rotulos().get(11));
        assertEquals(12.0, ano.grafico().series().get(0).valores().get(11));
        assertEquals(10.0, ano.grafico().series().get(0).valores().get(10));
    }

    @Test
    void cadastroSemCpf() {
        ClienteService.DadosCliente d = ClienteService.validar("Ana", "10/06/1990", "", "", true, "", "", false, "", "");
        assertNull(d.cpf());
        assertThrows(IllegalArgumentException.class,
                () -> ClienteService.validar("Ana", "10/06/1990", "", "", false, "", "", false, "", ""),
                "sem marcar a opção o CPF continua obrigatório");
        // menor com responsável sem CPF: basta o nome
        LocalDate menor = LocalDate.now().minusYears(10);
        String nasc = String.format("%02d/%02d/%04d", menor.getDayOfMonth(), menor.getMonthValue(), menor.getYear());
        ClienteService.DadosCliente m = ClienteService.validar("Bia", nasc, "", "", true, "Rita", "", true, "", "mãe");
        assertTrue(m.temResponsavel());
        assertNull(m.rCpf());
        assertThrows(IllegalArgumentException.class,
                () -> ClienteService.validar("Bia", nasc, "", "", true, "", "", true, "", ""), "responsável sem nome");
        assertThrows(IllegalArgumentException.class,
                () -> ClienteService.validar("Bia", nasc, "", "", true, "Rita", "", false, "", ""),
                "sem marcar, o CPF do responsável continua obrigatório");
    }
}
