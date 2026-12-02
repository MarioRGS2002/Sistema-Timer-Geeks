package geeks.model;

import geeks.dados.RelatorioDAO;
import geeks.dados.Transacao;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Relatórios simples do período do Faturamento (somente GERENTE). */
public class RelatoriosModel {
    private static final int LIMITE = 5;
    private final RelatorioDAO dao = new RelatorioDAO();

    /** Uma linha de relatório: o que (ex.: "PC01") e o detalhe (ex.: "12 sessões · 18h30min"). */
    public record Linha(String rotulo, String detalhe) {
    }

    /** Os três relatórios do período. */
    public record Relatorio(List<Linha> equipamentos, List<Linha> pico, List<Linha> clientes) {
    }

    public Relatorio periodo(PeriodoFaturamento periodo, LocalDate referencia) {
        Contexto.exigirGerente();
        LocalDate ini = periodo.inicio(referencia);
        LocalDate fim = periodo.inicio(periodo.deslocar(referencia, 1));
        LocalDateTime a = ini.atStartOfDay();
        LocalDateTime b = fim.atStartOfDay();
        return Transacao.consultar(c -> {
            List<Linha> equip = new ArrayList<>();
            for (Object[] r : dao.equipamentosMaisUsados(c, a, b, LIMITE)) {
                long seg = ((Number) r[2]).longValue();
                equip.add(new Linha((String) r[0], sessoes(r[1]) + "  ·  " + duracao(seg)));
            }
            List<Linha> pico = new ArrayList<>();
            for (Object[] r : dao.horariosDePico(c, a, b, LIMITE)) {
                int h = ((Number) r[0]).intValue();
                pico.add(new Linha(String.format("%02dh às %02dh", h, (h + 1) % 24), sessoes(r[1])));
            }
            List<Linha> clientes = new ArrayList<>();
            for (Object[] r : dao.clientesFrequentes(c, a, b, LIMITE)) {
                BigDecimal v = new BigDecimal(r[2].toString()).setScale(2, java.math.RoundingMode.HALF_UP);
                clientes.add(new Linha((String) r[0], sessoes(r[1]) + "  ·  " + Textos.moeda(v)));
            }
            return new Relatorio(equip, pico, clientes);
        });
    }

    // ------------------------------------------------------------------ gráficos de linhas

    /** Máximo de linhas por gráfico (as que mais aparecem); mais que isso fica confuso. */
    static final int LINHAS = 5;

    /** Os três gráficos de linhas do período do Faturamento. */
    public record Graficos(DadosGrafico usoEquipamentos, DadosGrafico horariosPico, DadosGrafico clientes) {
    }

    /**
     * Gráficos do mesmo período do gráfico de faturamento (sessões encerradas no período):
     * <ul>
     *   <li>uso das máquinas: horas de uso por dia (ou por hora, no período Dia) das que mais foram usadas;</li>
     *   <li>horários de pico: sessões e jogadores por hora do dia em que a sessão começou;</li>
     *   <li>clientes: clientes atendidos e as visitas dos mais frequentes, ao longo do período.</li>
     * </ul>
     */
    public Graficos graficos(PeriodoFaturamento periodo, LocalDate referencia) {
        Contexto.exigirGerente();
        LocalDate ini = periodo.inicio(referencia);
        LocalDate fim = periodo.inicio(periodo.deslocar(referencia, 1));
        LocalDateTime a = ini.atStartOfDay();
        LocalDateTime b = fim.atStartOfDay();
        List<RelatorioDAO.SessaoUso> sessoes = new ArrayList<>();
        List<RelatorioDAO.Jogador> jogadores = new ArrayList<>();
        Transacao.consultar(c -> {
            sessoes.addAll(dao.sessoesEncerradas(c, a, b));
            jogadores.addAll(dao.jogadores(c, a, b));
            return null;
        });
        return montarGraficos(periodo, ini, sessoes, jogadores, Relogio.agora());
    }

    /** Sem banco (testável): monta os três gráficos a partir das sessões do período. */
    static Graficos montarGraficos(PeriodoFaturamento periodo, LocalDate ini, List<RelatorioDAO.SessaoUso> sessoes,
                                   List<RelatorioDAO.Jogador> jogadores, LocalDateTime agora) {
        Eixo eixo = Eixo.de(periodo, ini, sessoes, agora);
        java.util.Map<Integer, Integer> baldeDaSessao = new java.util.HashMap<>();
        for (RelatorioDAO.SessaoUso s : sessoes) {
            baldeDaSessao.put(s.idSessao(), eixo.indice(s.inicio()));
        }

        // 1. uso das máquinas (horas), as mais usadas no período
        java.util.Map<String, double[]> horas = new java.util.LinkedHashMap<>();
        java.util.Map<String, Double> total = new java.util.HashMap<>();
        for (RelatorioDAO.SessaoUso s : sessoes) {
            double h = Math.max(0, Duration.between(s.inicio(), s.fim()).getSeconds()) / 3600.0;
            horas.computeIfAbsent(s.equipamento(), k -> new double[eixo.tamanho()])[baldeDaSessao.get(s.idSessao())] += h;
            total.merge(s.equipamento(), h, Double::sum);
        }
        List<DadosGrafico.Serie> uso = new ArrayList<>();
        for (String equip : maiores(total, LINHAS)) {
            uso.add(new DadosGrafico.Serie(equip, eixo.valores(horas.get(equip))));
        }
        DadosGrafico gUso = new DadosGrafico(eixo.rotulos, eixo.completos, uso, DadosGrafico.Unidade.HORAS);

        // 2. horários de pico: hora do dia em que a sessão começou (somando o período todo)
        int primeiraHora = Regras.HORA_ABRE;
        int ultimaHora = Regras.HORA_FECHA;
        for (RelatorioDAO.SessaoUso s : sessoes) {
            primeiraHora = Math.min(primeiraHora, s.inicio().getHour());
            ultimaHora = Math.max(ultimaHora, s.inicio().getHour());
        }
        int nHoras = ultimaHora - primeiraHora + 1;
        double[] porHora = new double[nHoras];
        double[] jogadoresPorHora = new double[nHoras];
        java.util.Map<Integer, Integer> horaDaSessao = new java.util.HashMap<>();
        for (RelatorioDAO.SessaoUso s : sessoes) {
            int i = s.inicio().getHour() - primeiraHora;
            porHora[i]++;
            horaDaSessao.put(s.idSessao(), i);
        }
        for (RelatorioDAO.Jogador j : jogadores) {
            Integer i = horaDaSessao.get(j.idSessao());
            if (i != null) {
                jogadoresPorHora[i]++;
            }
        }
        List<String> rotHoras = new ArrayList<>();
        List<String> compHoras = new ArrayList<>();
        List<Double> vSessoes = new ArrayList<>();
        List<Double> vJogadores = new ArrayList<>();
        for (int i = 0; i < nHoras; i++) {
            int h = primeiraHora + i;
            rotHoras.add(h + "h");
            compHoras.add(String.format("%02dh às %02dh", h, (h + 1) % 24));
            vSessoes.add(porHora[i]);
            vJogadores.add(jogadoresPorHora[i]);
        }
        DadosGrafico gPico = new DadosGrafico(rotHoras, compHoras,
                List.of(new DadosGrafico.Serie("Sessões começadas", vSessoes), new DadosGrafico.Serie("Jogadores", vJogadores)),
                DadosGrafico.Unidade.QUANTIDADE);

        // 3. clientes: atendidos (sem repetir no mesmo dia/hora) e as visitas dos mais frequentes
        java.util.List<java.util.Set<Integer>> distintos = new ArrayList<>();
        for (int i = 0; i < eixo.tamanho(); i++) {
            distintos.add(new java.util.HashSet<>());
        }
        java.util.Map<Integer, String> nomes = new java.util.HashMap<>();
        java.util.Map<Integer, double[]> visitas = new java.util.HashMap<>();
        java.util.Map<Integer, Double> visitasTotal = new java.util.HashMap<>();
        for (RelatorioDAO.Jogador j : jogadores) {
            Integer i = baldeDaSessao.get(j.idSessao());
            if (i == null) {
                continue;
            }
            distintos.get(i).add(j.idCliente());
            nomes.put(j.idCliente(), j.nome());
            visitas.computeIfAbsent(j.idCliente(), k -> new double[eixo.tamanho()])[i]++;
            visitasTotal.merge(j.idCliente(), 1.0, Double::sum);
        }
        double[] atendidos = new double[eixo.tamanho()];
        for (int i = 0; i < eixo.tamanho(); i++) {
            atendidos[i] = distintos.get(i).size();
        }
        List<DadosGrafico.Serie> cli = new ArrayList<>();
        cli.add(new DadosGrafico.Serie("Clientes atendidos", eixo.valores(atendidos)));
        for (Integer id : maiores(visitasTotal, LINHAS - 1)) {
            cli.add(new DadosGrafico.Serie(nomes.get(id), eixo.valores(visitas.get(id))));
        }
        DadosGrafico gCli = new DadosGrafico(eixo.rotulos, eixo.completos, cli, DadosGrafico.Unidade.QUANTIDADE);
        return new Graficos(gUso, gPico, gCli);
    }

    /** As chaves com os maiores totais (empate: ordem alfabética do texto da chave), no máximo {@code n}. */
    private static <K> List<K> maiores(java.util.Map<K, Double> totais, int n) {
        return totais.entrySet().stream()
                .sorted(java.util.Map.Entry.<K, Double>comparingByValue().reversed()
                        .thenComparing(e -> String.valueOf(e.getKey())))
                .limit(n).map(java.util.Map.Entry::getKey).toList();
    }

    /**
     * Eixo X igual ao do gráfico de faturamento: horas do dia (período Dia) ou dias (Semana e Mês).
     * Pontos no futuro ficam null (a linha para no "agora").
     */
    static final class Eixo {
        final List<String> rotulos = new ArrayList<>();
        final List<String> completos = new ArrayList<>();
        private final List<Boolean> futuro = new ArrayList<>();
        private final PeriodoFaturamento periodo;
        private final LocalDate ini;
        private int primeiraHora;

        private Eixo(PeriodoFaturamento periodo, LocalDate ini) {
            this.periodo = periodo;
            this.ini = ini;
        }

        static Eixo de(PeriodoFaturamento periodo, LocalDate ini, List<RelatorioDAO.SessaoUso> sessoes, LocalDateTime agora) {
            Eixo e = new Eixo(periodo, ini);
            if (periodo == PeriodoFaturamento.DIA) {
                int primeira = Regras.HORA_ABRE;
                int ultima = Regras.HORA_FECHA;
                for (RelatorioDAO.SessaoUso s : sessoes) {
                    if (s.inicio().toLocalDate().equals(ini)) {
                        primeira = Math.min(primeira, s.inicio().getHour());
                        ultima = Math.max(ultima, s.inicio().getHour());
                    }
                }
                e.primeiraHora = primeira;
                for (int h = primeira; h <= ultima; h++) {
                    e.rotulos.add(h + "h");
                    e.completos.add(String.format("%02dh às %02dh", h, (h + 1) % 24));
                    e.futuro.add(ini.isAfter(agora.toLocalDate()) || (ini.equals(agora.toLocalDate()) && h > agora.getHour()));
                }
            } else {
                int dias = periodo == PeriodoFaturamento.SEMANA ? 7 : ini.lengthOfMonth();
                for (int i = 0; i < dias; i++) {
                    LocalDate d = ini.plusDays(i);
                    e.rotulos.add(periodo == PeriodoFaturamento.SEMANA ? Textos.diaCurto(d.getDayOfWeek())
                            : String.valueOf(d.getDayOfMonth()));
                    e.completos.add(Textos.maiuscula(Textos.dia(d.getDayOfWeek())) + ", " + d.getDayOfMonth()
                            + " de " + Textos.mes(d.getMonth()));
                    e.futuro.add(d.isAfter(agora.toLocalDate()));
                }
            }
            return e;
        }

        int tamanho() {
            return rotulos.size();
        }

        /** Ponto do eixo de um momento (fora do período fica no primeiro ou no último ponto). */
        int indice(LocalDateTime t) {
            long i = periodo == PeriodoFaturamento.DIA
                    ? (t.toLocalDate().isBefore(ini) ? 0 : t.getHour() - primeiraHora)
                    : java.time.temporal.ChronoUnit.DAYS.between(ini, t.toLocalDate());
            return (int) Math.max(0, Math.min(tamanho() - 1, i));
        }

        /** Valores por ponto (sem dados = 0); futuro = null. */
        List<Double> valores(double[] v) {
            List<Double> l = new ArrayList<>();
            for (int i = 0; i < tamanho(); i++) {
                l.add(futuro.get(i) ? null : (v == null ? 0.0 : Math.round(v[i] * 100) / 100.0));
            }
            return l;
        }
    }

    private static String sessoes(Object n) {
        long q = ((Number) n).longValue();
        return q + (q == 1 ? " sessão" : " sessões");
    }

    private static String duracao(long segundos) {
        Duration d = Duration.ofSeconds(segundos);
        return d.toHours() + "h" + String.format("%02d", d.toMinutesPart()) + "min";
    }
}
