package geeks.model;

import geeks.dados.EquipamentoDAO;
import geeks.dados.PrecoDAO;
import geeks.dados.Transacao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tela Loja (só gerente): equipamentos (cadastrar, manutenção) e preços (valor da hora por tipo e
 * mensalidade do Clube). Mudar o preço não muda sessões já abertas (o valor da hora fica gravado
 * em cada sessão quando ela começa).
 */
public class LojaModel {
    public static final BigDecimal PRECO_MAXIMO = new BigDecimal("1000.00");
    private final EquipamentoDAO dao = new EquipamentoDAO();
    private final PrecoDAO precos = new PrecoDAO();

    /** Um equipamento como a tela Loja mostra. */
    public record Equipamento(int id, String nome, String tipo, String status, int reservasFuturas) {
        public boolean emManutencao() {
            return "INDISPONIVEL".equals(status);
        }

        public boolean emUso() {
            return "EM_USO".equals(status);
        }
    }

    public List<Equipamento> equipamentos() {
        Contexto.exigirGerente();
        LocalDateTime agora = Relogio.agora();
        return Transacao.consultar(c -> dao.listarTodos(c, agora).stream()
                .map(r -> new Equipamento(r.id(), r.identificador(), r.tipo(), r.status(), r.reservasFuturas())).toList());
    }

    public List<String> tipos() {
        return Transacao.consultar(c -> List.copyOf(dao.precosPorTipo(c).keySet()));
    }

    public void cadastrar(String nome, String tipo) {
        Contexto.exigirGerente();
        String n = nome == null ? "" : nome.trim();
        if (n.isEmpty() || n.length() > 50) {
            throw new IllegalArgumentException("Dê um nome de 1 a 50 caracteres ao equipamento (ex.: PC05).");
        }
        int novos = Transacao.executar(c -> dao.inserir(c, n, tipo));
        if (novos == 0) {
            throw new IllegalArgumentException("Já existe um equipamento chamado " + n + ".");
        }
    }

    /**
     * Coloca em manutenção (some das telas de sessão e reserva) ou volta a usar.
     * @return quantas reservas futuras ativas o equipamento tem (para avisar o gerente)
     */
    public int manutencao(int idEquipamento, boolean emManutencao) {
        Contexto.exigirGerente();
        LocalDateTime agora = Relogio.agora();
        return Transacao.executar(c -> {
            String status = dao.statusTravando(c, idEquipamento);
            if (emManutencao && "EM_USO".equals(status)) {
                throw new RegraNegocioException("Esse equipamento está em uso agora. Encerre a sessão antes de colocar em manutenção.");
            }
            dao.definirManutencao(c, idEquipamento, emManutencao);
            return dao.listarTodos(c, agora).stream().filter(r -> r.id() == idEquipamento)
                    .mapToInt(geeks.dados.EquipamentoDAO.LinhaEquipamento::reservasFuturas).findFirst().orElse(0);
        });
    }

    /** Preços atuais: valor da hora de cada tipo (na ordem) e, por último, "Clube Geeks" -> mensalidade. */
    public Map<String, BigDecimal> precos() {
        Map<String, BigDecimal> m = new LinkedHashMap<>(Transacao.consultar(dao::precosPorTipo));
        Transacao.consultar(dao::planoClube).ifPresent(p -> m.put(Plano.CLUBE.getNome(), p.mensalidade()));
        return m;
    }

    /** Grava os preços. Valores de 0 a 1000, com centavos. As telas passam a usar os novos na hora. */
    public void alterarPrecos(Map<String, BigDecimal> valorHoraPorTipo, BigDecimal mensalidadeClube) {
        Contexto.exigirGerente();
        for (BigDecimal v : valorHoraPorTipo.values()) {
            validarPreco(v);
        }
        validarPreco(mensalidadeClube);
        int idFuncionario = Contexto.idFuncionario();
        LocalDateTime agora = Relogio.agora().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        Transacao.executar(c -> {
            // preços antes da mudança: só o que mudou de verdade entra no histórico
            Map<String, BigDecimal> antes = dao.precosPorTipo(c);
            for (Map.Entry<String, BigDecimal> e : valorHoraPorTipo.entrySet()) {
                BigDecimal novo = e.getValue().setScale(2, RoundingMode.HALF_UP);
                BigDecimal velho = antes.get(e.getKey());
                if (velho == null) {
                    continue; // tipo que não existe no banco: nada a gravar
                }
                dao.alterarValorHora(c, e.getKey(), novo);
                if (velho.compareTo(novo) != 0) {
                    precos.registrar(c, e.getKey(), PrecoDAO.HORA, novo, agora, idFuncionario);
                }
            }
            BigDecimal clube = mensalidadeClube.setScale(2, RoundingMode.HALF_UP);
            java.util.Optional<PlanoClube> planoAntes = dao.planoClube(c);
            dao.alterarMensalidadeClube(c, clube);
            if (planoAntes.isPresent() && planoAntes.get().mensalidade().compareTo(clube) != 0) {
                precos.registrar(c, Plano.CLUBE.getNome(), PrecoDAO.MENSALIDADE, clube, agora, idFuncionario);
            }
            return null; // as telas passam a mostrar o novo preço ao recarregar (GeeksModel.recarregarDispositivos)
        });
    }

    // ------------------------------------------------------------------ histórico de preços

    /** Uma mudança de preço para a lista "Registro" (de quanto para quanto, quando e quem). */
    public record MudancaPreco(LocalDateTime quando, String item, BigDecimal de, BigDecimal para, String quem) {
    }

    /** Histórico de um período: gráfico de linhas (preço em vigor em cada dia ou mês) e as mudanças. */
    public record HistoricoPrecos(String titulo, DadosGrafico grafico, List<MudancaPreco> mudancas) {
    }

    /**
     * Histórico dos preços no período (só gerente).
     * @param mensalidade false = valor da hora de cada tipo; true = mensalidade do Clube
     */
    public HistoricoPrecos historico(PeriodoPreco periodo, LocalDate referencia, boolean mensalidade) {
        Contexto.exigirGerente();
        LocalDate fim = periodo.fim(referencia);
        List<PrecoDAO.Registro> registros = Transacao.consultar(c ->
                precos.ate(c, mensalidade ? PrecoDAO.MENSALIDADE : PrecoDAO.HORA, fim.atStartOfDay()));
        List<String> ordem = mensalidade ? List.of(Plano.CLUBE.getNome()) : tipos();
        return montarHistorico(periodo, referencia, registros, ordem, Relogio.hoje());
    }

    /** Sem banco (testável). {@code ordem}: as linhas do gráfico, na ordem da tela. */
    static HistoricoPrecos montarHistorico(PeriodoPreco periodo, LocalDate referencia, List<PrecoDAO.Registro> registros,
                                           List<String> ordem, LocalDate hoje) {
        LocalDate ini = periodo.inicio(referencia);
        LocalDate fim = periodo.fim(referencia);
        List<String> rotulos = new java.util.ArrayList<>();
        List<String> completos = new java.util.ArrayList<>();
        List<LocalDate> pontos = new java.util.ArrayList<>(); // o preço de cada ponto é o que valia no fim dele
        if (periodo == PeriodoPreco.MES) {
            for (LocalDate d = ini; d.isBefore(fim); d = d.plusDays(1)) {
                rotulos.add(String.valueOf(d.getDayOfMonth()));
                completos.add(Textos.dataExtenso(d));
                pontos.add(d);
            }
        } else {
            for (LocalDate d = ini; d.isBefore(fim); d = d.plusMonths(1)) {
                rotulos.add(Textos.maiuscula(Textos.mesCurto(d.getMonth())));
                completos.add(Textos.maiuscula(Textos.mes(d.getMonth())) + " de " + d.getYear());
                pontos.add(d);
            }
        }
        // itens que aparecem no histórico mas não estão mais na ordem (tipo renomeado) entram no fim
        List<String> itens = new java.util.ArrayList<>(ordem);
        for (PrecoDAO.Registro r : registros) {
            if (!itens.contains(r.item())) {
                itens.add(r.item());
            }
        }
        List<DadosGrafico.Serie> series = new java.util.ArrayList<>();
        for (String item : itens) {
            List<Double> valores = new java.util.ArrayList<>();
            for (LocalDate p : pontos) {
                if (p.isAfter(hoje)) {
                    valores.add(null);
                    continue;
                }
                LocalDate fimPonto = periodo == PeriodoPreco.MES ? p.plusDays(1) : p.plusMonths(1);
                LocalDateTime limite = (fimPonto.isAfter(hoje) ? hoje.plusDays(1) : fimPonto).atStartOfDay();
                BigDecimal emVigor = null;
                for (PrecoDAO.Registro r : registros) {
                    if (r.item().equals(item) && r.dataHora().isBefore(limite)) {
                        emVigor = r.valor();
                    }
                }
                valores.add(emVigor == null ? null : emVigor.doubleValue());
            }
            series.add(new DadosGrafico.Serie(item, valores));
        }
        // mudanças dentro do período, mais novas primeiro, com o valor anterior
        List<MudancaPreco> mudancas = new java.util.ArrayList<>();
        Map<String, BigDecimal> anterior = new java.util.HashMap<>();
        for (PrecoDAO.Registro r : registros) {
            if (!r.dataHora().toLocalDate().isBefore(ini) && r.dataHora().toLocalDate().isBefore(fim)) {
                mudancas.add(0, new MudancaPreco(r.dataHora(), r.item(), anterior.get(r.item()), r.valor(),
                        r.funcionario() == null ? "preço inicial" : r.funcionario()));
            }
            anterior.put(r.item(), r.valor());
        }
        String titulo = periodo == PeriodoPreco.MES
                ? Textos.maiuscula(Textos.mes(ini.getMonth())) + " de " + ini.getYear()
                : String.valueOf(ini.getYear());
        return new HistoricoPrecos(titulo, new DadosGrafico(rotulos, completos, series, DadosGrafico.Unidade.MOEDA), mudancas);
    }

    private static void validarPreco(BigDecimal v) {
        if (v == null || v.signum() < 0 || v.compareTo(PRECO_MAXIMO) > 0) {
            throw new IllegalArgumentException("Preço inválido: use um valor de 0,00 a 1.000,00.");
        }
    }
}
