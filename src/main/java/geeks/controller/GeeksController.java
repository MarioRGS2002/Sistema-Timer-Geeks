package geeks.controller;

import geeks.model.Cliente;
import geeks.model.Dispositivo;
import geeks.model.FaturamentoModel;
import geeks.model.Funcionario;
import geeks.model.FuncionariosModel;
import geeks.model.Perfil;
import geeks.view.FormFuncionario;
import geeks.view.FormEncerrarSessao;
import geeks.model.PreviaEncerramento;
import geeks.model.AvisoReserva;
import geeks.model.Contexto;
import geeks.model.Regras;
import javax.swing.SwingUtilities;
import java.math.BigDecimal;
import geeks.model.GeeksModel;
import geeks.model.PeriodoFaturamento;
import geeks.model.SerieFaturamento;
import geeks.model.Usuario;
import geeks.model.Plano;
import geeks.model.Relogio;
import geeks.model.Reserva;
import geeks.model.Sessao;
import geeks.view.Dialogos;
import geeks.view.Formatador;
import geeks.view.JanelaPrincipal;

import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;

/** Conecta a View (telas) às regras de negócio do Model. */
public class GeeksController {
    private final GeeksModel model;
    private final JanelaPrincipal view;

    private Cliente clienteDoClube;
    private YearMonth mesAtual = YearMonth.now();
    private LocalDate diaSelecionado = Relogio.hoje();

    private final boolean gerente;
    private final FaturamentoModel faturamento = new FaturamentoModel();
    private final FuncionariosModel funcionarios = new FuncionariosModel();
    private final geeks.model.CaixaModel caixa = new geeks.model.CaixaModel();
    private final geeks.model.LojaModel loja = new geeks.model.LojaModel();
    private final geeks.model.RelatoriosModel relatorios = new geeks.model.RelatoriosModel();
    private LocalDate diaCaixa = Relogio.hoje();
    private final int idLogado;
    private Timer timer;
    /** Reservas já avisadas nesta execução (o aviso de sessão acabando fica marcado no banco). */
    private final java.util.Set<Integer> reservasAvisadas = new java.util.HashSet<>();
    private boolean mostrandoAviso;
    private PeriodoFaturamento periodoFaturamento = PeriodoFaturamento.SEMANA;
    private LocalDate referenciaFaturamento = Relogio.hoje();

    public GeeksController(Usuario usuario) {
        this.gerente = usuario != null && usuario.isGerente();
        this.idLogado = usuario == null ? 0 : usuario.getIdFuncionario();
        this.model = new GeeksModel();
        this.view = new JanelaPrincipal(gerente);

        ligarNavegacao();
        ligarSessoes();
        ligarReservas();
        ligarHistorico();
        ligarClube();
        ligarCadastro();
        if (gerente) {
            ligarFaturamento();
            ligarFuncionarios();
            ligarCaixa();
            ligarLoja();
        }
        if (usuario != null) {
            view.setUsuario(usuario.getNome(), usuario.getPerfil().getRotulo());
        }
        view.addListenerSair(e -> sair());
        view.getPainelSessoes().setMostrarFaturamento(gerente);
        view.getPainelClube().setPodeCancelar(gerente);
        view.getPainelClube().atualizarPreco(model.getMensalidadeClube());

        // A cada 30 segundos: tempo e valor das sessões ativas e os avisos (tempo acabando, reserva chegando)
        timer = new Timer(30_000, e -> {
            atualizarSessoes();
            verificarAvisos();
        });
        timer.start();

        atualizarTudo();
        SwingUtilities.invokeLater(this::verificarAvisos);
        view.mostrarTela(JanelaPrincipal.SESSOES);
        view.setVisible(true);
    }

    // ---------- Ligações View -> Model ----------

    private void ligarNavegacao() {
        view.addListenerNavegacao(e -> {
            String tela = e.getActionCommand();
            if ((JanelaPrincipal.FATURAMENTO.equals(tela) || JanelaPrincipal.FUNCIONARIOS.equals(tela)
                    || JanelaPrincipal.CAIXA.equals(tela) || JanelaPrincipal.LOJA.equals(tela)) && !gerente) {
                return; // faturamento, caixa, funcionários e loja são exclusivos do gerente
            }
            if (JanelaPrincipal.FUNCIONARIOS.equals(tela)) {
                atualizarFuncionarios();
            }
            if (JanelaPrincipal.CAIXA.equals(tela)) {
                atualizarCaixa();
            }
            if (JanelaPrincipal.CLUBE.equals(tela)) {
                view.getPainelClube().atualizarVencendo(model.clubeVencendo(7));
            }
            if (JanelaPrincipal.LOJA.equals(tela)) {
                atualizarLoja();
            }
            view.mostrarTela(tela);
        });
    }

    private void ligarSessoes() {
        view.getPainelSessoes().addListenerNovaSessao(e -> novaSessao());
        view.getPainelSessoes().addListenerEncerrarSessao(e -> encerrarSessao(e.getActionCommand()));
        view.getPainelSessoes().addListenerMaisTempo(e -> maisTempo(e.getActionCommand()));
        view.getPainelSessoes().addListenerAdicionarJogador(e -> adicionarJogador(e.getActionCommand()));
    }

    private void ligarReservas() {
        view.getPainelReservas().addListenerMesAnterior(e -> {
            mesAtual = mesAtual.minusMonths(1);
            atualizarReservas();
        });
        view.getPainelReservas().addListenerProximoMes(e -> {
            mesAtual = mesAtual.plusMonths(1);
            atualizarReservas();
        });
        view.getPainelReservas().addListenerSelecionarDia(e -> {
            diaSelecionado = LocalDate.parse(e.getActionCommand());
            mesAtual = YearMonth.from(diaSelecionado);
            atualizarReservas();
        });
        view.getPainelReservas().addListenerRegistrar(e -> registrarReserva());
        view.getPainelReservas().addListenerGerenciar(e -> cancelarReserva());
        view.getPainelReservas().addListenerAlterar(e -> alterarReserva());
    }

    private void ligarHistorico() {
        view.getPainelHistorico().addListenerFiltro(e -> atualizarHistorico());
        atrasoBusca.setRepeats(false);
        view.getPainelHistorico().addListenerBusca(new AoDigitar(atrasoBusca::restart));
        view.getPainelHistorico().addListenerDadosUsuario(e -> {
            mostrarFicha(Integer.parseInt(e.getActionCommand()));
        });
    }

    private void ligarClube() {
        view.getPainelClube().addListenerBuscar(e -> buscarClienteDoClube());
        view.getPainelClube().addListenerAssinar(e -> assinarPlano(Plano.valueOf(e.getActionCommand())));
        view.getPainelClube().addListenerCancelar(e -> cancelarAssinatura());
        view.getPainelClube().addListenerNovoCliente(e -> view.mostrarTela(JanelaPrincipal.CADASTROS));
        view.getPainelClube().addListenerVencendo(e -> {
            clienteDoClube = model.getFicha(Integer.parseInt(e.getActionCommand())).getCliente();
            mostrarClienteDoClube();
        });
    }

    private void ligarCadastro() {
        view.getPainelCadastro().addListenerSalvar(e -> salvarCadastro());
        view.getPainelCadastro().addListenerLimpar(e -> view.getPainelCadastro().limparCampos());
    }

    // ---------- Atualização das telas ----------

    private void atualizarTudo() {
        atualizarSessoes();
        atualizarReservas();
        atualizarHistorico();
        if (gerente) {
            atualizarFaturamento();
        }
    }

    // ---------- Faturamento (somente gerente) ----------

    private void ligarFaturamento() {
        view.getPainelFaturamento().addListenerPeriodo(e -> {
            periodoFaturamento = PeriodoFaturamento.valueOf(e.getActionCommand());
            atualizarFaturamento();
        });
        view.getPainelFaturamento().addListenerAnterior(e -> {
            referenciaFaturamento = periodoFaturamento.deslocar(referenciaFaturamento, -1);
            atualizarFaturamento();
        });
        view.getPainelFaturamento().addListenerProximo(e -> {
            referenciaFaturamento = periodoFaturamento.deslocar(referenciaFaturamento, 1);
            atualizarFaturamento();
        });
        view.getPainelFaturamento().addListenerHoje(e -> {
            referenciaFaturamento = Relogio.hoje();
            atualizarFaturamento();
        });
    }

    private void atualizarFaturamento() {
        LocalDate hoje = Relogio.hoje();
        SerieFaturamento serie = faturamento.serie(periodoFaturamento, referenciaFaturamento);
        boolean podeAvancar = !periodoFaturamento.inicio(periodoFaturamento.deslocar(referenciaFaturamento, 1)).isAfter(hoje);
        boolean periodoAtual = periodoFaturamento.inicio(referenciaFaturamento).equals(periodoFaturamento.inicio(hoje));
        view.getPainelFaturamento().atualizar(serie, podeAvancar, periodoAtual);
        view.getPainelFaturamento().atualizarRelatorios(relatorios.periodo(periodoFaturamento, referenciaFaturamento));
        view.getPainelFaturamento().atualizarGraficos(relatorios.graficos(periodoFaturamento, referenciaFaturamento));
    }

    // ---------- Caixa e estorno (somente gerente) ----------

    private void ligarCaixa() {
        var p = view.getPainelCaixa();
        p.addListenerAnterior(e -> {
            diaCaixa = diaCaixa.minusDays(1);
            atualizarCaixa();
        });
        p.addListenerProximo(e -> {
            diaCaixa = diaCaixa.plusDays(1);
            atualizarCaixa();
        });
        p.addListenerHoje(e -> {
            diaCaixa = Relogio.hoje();
            atualizarCaixa();
        });
        p.addListenerEstornar(e -> estornar(Integer.parseInt(e.getActionCommand())));
    }

    private void atualizarCaixa() {
        view.getPainelCaixa().atualizar(caixa.dia(diaCaixa), diaCaixa.isBefore(Relogio.hoje()));
    }

    private void estornar(int idPagamento) {
        geeks.model.LancamentoCaixa.Pagamento pag = caixa.dia(diaCaixa).pagamentos.stream()
                .filter(x -> x.idPagamento() == idPagamento).findFirst().orElse(null);
        if (pag == null) {
            return;
        }
        String[] r = Dialogos.pedirEstorno(view, pag);
        if (r == null) {
            return;
        }
        BigDecimal valor = geeks.model.CaixaModel.lerValor(r[0]);
        if (valor == null) {
            Dialogos.erro(view, "Valor inválido. Use por exemplo 10,00.");
            return;
        }
        try {
            caixa.estornar(idPagamento, valor, r[1]);
            atualizarCaixa();
            atualizarSessoes();
            atualizarFaturamento();
            Dialogos.sucesso(view, "Estorno de " + Formatador.moeda(valor) + " registrado.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    // ---------- Loja: equipamentos e preços (somente gerente) ----------

    private void ligarLoja() {
        var p = view.getPainelLoja();
        ligarHistoricoPrecos();
        p.addListenerSalvarPrecos(e -> salvarPrecos());
        p.addListenerAdicionar(e -> {
            try {
                loja.cadastrar(p.getNomeEquipamento(), p.getTipoEquipamento());
                p.limparNovoEquipamento();
                depoisDeMudarEquipamentos();
            } catch (IllegalArgumentException | IllegalStateException ex) {
                Dialogos.erro(view, ex.getMessage());
            }
        });
        p.addListenerManutencao(e -> {
            String[] partes = e.getActionCommand().split(":", 3);
            boolean colocar = "manutencao".equals(partes[1]);
            if (colocar && !Dialogos.confirmar(view, "Manutenção", partes[2] + " vai sumir das telas de sessão e de "
                    + "reserva até você clicar em \"Voltar a usar\".", "Colocar em manutenção", true)) {
                return;
            }
            try {
                int reservas = loja.manutencao(Integer.parseInt(partes[0]), colocar);
                depoisDeMudarEquipamentos();
                if (colocar && reservas > 0) {
                    Dialogos.info(view, partes[2] + " tem " + reservas + (reservas == 1 ? " reserva marcada" : " reservas marcadas")
                            + ". Veja em Reservas e combine outro equipamento com o cliente.");
                }
            } catch (IllegalArgumentException | IllegalStateException ex) {
                Dialogos.erro(view, ex.getMessage());
            }
        });
    }

    private void atualizarLoja() {
        view.getPainelLoja().atualizarPrecos(loja.precos());
        view.getPainelLoja().atualizarEquipamentos(loja.equipamentos(), loja.tipos());
        atualizarHistoricoPrecos();
    }

    /** Data de referência do histórico de preços (o mês ou o ano mostrado). */
    private LocalDate referenciaPrecos = Relogio.hoje();

    private void ligarHistoricoPrecos() {
        var p = view.getPainelLoja();
        p.addListenerHistorico(this::atualizarHistoricoPrecos);
        p.addListenerPrecoAnterior(e -> {
            referenciaPrecos = p.getPeriodoPreco().deslocar(referenciaPrecos, -1);
            atualizarHistoricoPrecos();
        });
        p.addListenerPrecoProximo(e -> {
            referenciaPrecos = p.getPeriodoPreco().deslocar(referenciaPrecos, 1);
            atualizarHistoricoPrecos();
        });
        p.addListenerPrecoHoje(e -> {
            referenciaPrecos = Relogio.hoje();
            atualizarHistoricoPrecos();
        });
    }

    private void atualizarHistoricoPrecos() {
        var p = view.getPainelLoja();
        geeks.model.PeriodoPreco periodo = p.getPeriodoPreco();
        LocalDate hoje = Relogio.hoje();
        if (periodo.inicio(referenciaPrecos).isAfter(hoje)) {
            referenciaPrecos = hoje; // ex.: trocou de Ano para Mês num período futuro
        }
        boolean podeAvancar = !periodo.fim(referenciaPrecos).isAfter(hoje);
        boolean atual = periodo.inicio(referenciaPrecos).equals(periodo.inicio(hoje));
        p.atualizarHistorico(loja.historico(periodo, referenciaPrecos, p.isHistoricoMensalidade()), podeAvancar, atual);
    }

    private void depoisDeMudarEquipamentos() {
        model.recarregarDispositivos();
        atualizarLoja();
        atualizarSessoes();
        atualizarReservas();
    }

    private void salvarPrecos() {
        java.util.Map<String, String> digitados = view.getPainelLoja().getPrecosDigitados();
        java.util.Map<String, BigDecimal> tipos = new java.util.LinkedHashMap<>();
        BigDecimal clube = null;
        for (java.util.Map.Entry<String, String> e : digitados.entrySet()) {
            BigDecimal v = geeks.model.CaixaModel.lerValor(e.getValue());
            if (v == null) {
                Dialogos.erro(view, "Preço inválido em " + e.getKey() + ". Use por exemplo 10,00.");
                return;
            }
            if (e.getKey().equals(Plano.CLUBE.getNome())) {
                clube = v;
            } else {
                tipos.put(e.getKey(), v);
            }
        }
        try {
            loja.alterarPrecos(tipos, clube);
            model.recarregarDispositivos();
            view.getPainelClube().atualizarPreco(model.getMensalidadeClube());
            atualizarLoja();
            atualizarSessoes();
            Dialogos.sucesso(view, "Preços salvos. Valem para as sessões que começarem a partir de agora.");
        } catch (IllegalArgumentException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    // ---------- Ficha e edição do cliente ----------

    private void mostrarFicha(int idCliente) {
        geeks.model.FichaCliente ficha = model.getFicha(idCliente);
        if (ficha == null) {
            Dialogos.info(view, "Não encontrei o cadastro desse cliente.");
            return;
        }
        Dialogos.AcaoFicha acao = Dialogos.mostrarCliente(view, ficha, gerente);
        if (acao == Dialogos.AcaoFicha.REMOVER_DADOS) {
            removerDadosCliente(idCliente);
            return;
        }
        if (acao != Dialogos.AcaoFicha.EDITAR) {
            return;
        }
        String[] valores = null;
        while (true) {
            geeks.view.FormEditarCliente form = Dialogos.editarCliente(view, ficha, valores);
            if (form == null) {
                return;
            }
            valores = form.getValores();
            try {
                Cliente c = model.atualizarCliente(idCliente, valores[0], valores[1], valores[2], valores[3], valores[5],
                        form.isResponsavelSemCpf(), valores[6], valores[4]);
                atualizarHistorico();
                atualizarSessoes();
                Dialogos.sucesso(view, "Cadastro de " + c.getNome() + " atualizado.");
                return;
            } catch (IllegalArgumentException | IllegalStateException ex) {
                Dialogos.erro(view, ex.getMessage()); // volta para o formulário com o que foi digitado
            }
        }
    }

    /**
     * LGPD: o gerente remove os dados pessoais do cliente. Mostra o que vai acontecer e pede para
     * digitar o nome de novo (a regra e a permissão também são conferidas no model).
     */
    private void removerDadosCliente(int idCliente) {
        try {
            geeks.model.ClienteService.PreviaRemocao p = model.previaRemocao(idCliente);
            StringBuilder msg = new StringBuilder("Remover os dados pessoais de ").append(p.nome()).append("?\n\n")
                    .append("Nome, CPF, telefone e responsável serão apagados. O histórico de sessões e o faturamento continuam,\n")
                    .append("mas sem identificar a pessoa. Isso NÃO pode ser desfeito.\n");
            if (p.reservasAtivas() > 0) {
                msg.append("\n- ").append(p.reservasAtivas()).append(" reserva(s) ativa(s) serão canceladas.");
            }
            if (p.clubeAtivo()) {
                msg.append("\n- A assinatura do Clube será cancelada (estorno, se houver, pelo Caixa).");
            }
            if (p.minutosCredito() > 0) {
                msg.append("\n- O crédito de ").append(p.minutosCredito()).append(" min será perdido.");
            }
            msg.append("\n\nPara confirmar, digite o nome do cliente:");
            String digitado = Dialogos.pedirTexto(view, "Remover dados pessoais", msg.toString());
            if (digitado == null) {
                return;
            }
            model.removerDadosCliente(idCliente, digitado);
            atualizarHistorico();
            atualizarReservas();
            Dialogos.sucesso(view, "Dados pessoais removidos. O cliente aparece como \"Cliente removido #" + idCliente + "\".");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    // ---------- Sair e avisos ----------

    /** Volta para a tela de login (ex.: o atendente sai e o gerente entra no mesmo computador). */
    private void sair() {
        if (!Dialogos.confirmar(view, "Sair", "Sair do sistema e voltar para a tela de login? As sessões ativas continuam "
                + "contando normalmente.", "Sair", false)) {
            return;
        }
        voltarAoLogin();
    }

    private void voltarAoLogin() {
        timer.stop();
        atrasoBusca.stop();
        Contexto.sair();
        view.dispose();
        new LoginController();
    }

    /** O funcionário foi desativado ou excluído em outro computador: avisa e volta para o login. */
    private void acessoEncerrado() {
        if (!view.isDisplayable()) {
            return;
        }
        voltarAoLogin();
        Dialogos.info(null, "Seu acesso foi desativado pelo gerente. Entre com outro usuário.");
    }

    /**
     * Avisos: sessão de tempo fechado acabando (ou acabada) e reserva começando em poucos minutos.
     * Um aviso por sessão (marcado no banco, vale para todos os computadores) e por reserva.
     */
    private record Avisos(List<Sessao> sessoes, List<Reserva> reservas) {
    }

    private final Fundo.Unica<Avisos> fundoAvisos = new Fundo.Unica<>();

    private void verificarAvisos() {
        if (mostrandoAviso || !view.isDisplayable()) {
            return;
        }
        fundoAvisos.pedir(() -> new Avisos(model.sessoesParaAvisar(Regras.ALERTA_RESERVA_MINUTOS),
                model.reservasChegando(Regras.ALERTA_RESERVA_MINUTOS)), this::mostrarAvisos);
    }

    private void mostrarAvisos(Avisos a) {
        if (mostrandoAviso || !view.isDisplayable()) {
            return;
        }
        List<String> avisos = new java.util.ArrayList<>();
        for (Sessao s : a.sessoes()) {
            String quem = s.getCliente().getNome() + " em " + s.getDispositivo().getNome();
            if (s.getPrevisto() == null) {
                avisos.add(quem + ": tempo livre aberto há " + Formatador.duracao(s.getDuracao())
                        + ". O cliente ainda está jogando? Se já foi embora, encerre a sessão"
                        + (gerente ? " informando a saída real." : " (o gerente pode corrigir o horário de saída)."));
                continue;
            }
            long falta = java.time.Duration.between(Relogio.agora(), s.getPrevisto()).toMinutes();
            avisos.add(quem + (falta > 0 ? ": o tempo acaba em " + falta + " min (" + s.getPrevisto().toLocalTime().withNano(0) + ")."
                    : ": o tempo combinado acabou às " + s.getPrevisto().toLocalTime().withNano(0) + "."));
        }
        for (Reserva r : a.reservas()) {
            if (reservasAvisadas.add(r.getIdReserva())) {
                avisos.add("Reserva de " + r.getCliente().getNome() + " em " + r.getDispositivo().getNome()
                        + " às " + r.getDataHora().toLocalTime() + ".");
            }
        }
        if (avisos.isEmpty()) {
            return;
        }
        mostrandoAviso = true;
        try {
            Dialogos.info(view, String.join("\n", avisos));
        } finally {
            mostrandoAviso = false;
        }
    }

    // ---------- Funcionários (somente gerente) ----------

    private void ligarFuncionarios() {
        var painel = view.getPainelFuncionarios();
        painel.addListenerNovo(e -> novoFuncionario());
        painel.addListenerTrocarSenha(e -> trocarSenha(Integer.parseInt(e.getActionCommand())));
        painel.addListenerDesativar(e -> desativarFuncionario(Integer.parseInt(e.getActionCommand())));
        painel.addListenerReativar(e -> reativarFuncionario(Integer.parseInt(e.getActionCommand())));
        painel.addListenerExcluir(e -> excluirFuncionario(Integer.parseInt(e.getActionCommand())));
    }

    private void excluirFuncionario(int id) {
        Funcionario f = funcionarioPorId(id);
        if (f == null || !Dialogos.confirmar(view, "Excluir funcionário",
                "Excluir " + f.getNome() + " (login \"" + f.getLogin() + "\")? Use para quem não trabalha mais na loja: "
                        + "ele não entra mais, sai da lista e não pode ser reativado (para voltar, cadastre de novo). "
                        + "As sessões e pagamentos que ele registrou continuam no histórico com o nome dele.",
                "Excluir", true)) {
            return;
        }
        try {
            funcionarios.excluir(id);
            atualizarFuncionarios();
            Dialogos.sucesso(view, f.getNome() + " foi excluído. O login \"" + f.getLogin() + "\" ficou livre.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    private void atualizarFuncionarios() {
        view.getPainelFuncionarios().atualizar(funcionarios.listar(), idLogado);
    }

    private Funcionario funcionarioPorId(int id) {
        return funcionarios.listar().stream().filter(f -> f.getId() == id).findFirst().orElse(null);
    }

    private void novoFuncionario() {
        FormFuncionario form = Dialogos.pedirNovoFuncionario(view);
        if (form == null) {
            return;
        }
        try {
            Funcionario f = funcionarios.cadastrar(form.getLogin(), form.getNome(),
                    form.isGerente() ? Perfil.GERENTE : Perfil.ATENDENTE, form.getSenha(), form.getConfirmacao());
            atualizarFuncionarios();
            Dialogos.sucesso(view, f.getNome() + " já pode entrar com o login \"" + f.getLogin() + "\".");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        } finally {
            form.limparSenhas();
        }
    }

    private void trocarSenha(int id) {
        Funcionario f = funcionarioPorId(id);
        if (f == null) {
            return;
        }
        FormFuncionario form = Dialogos.pedirNovaSenha(view, f.getNome());
        if (form == null) {
            return;
        }
        try {
            funcionarios.trocarSenha(id, form.getSenha(), form.getConfirmacao());
            Dialogos.sucesso(view, "Senha de " + f.getNome() + " alterada.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        } finally {
            form.limparSenhas();
        }
    }

    private void desativarFuncionario(int id) {
        Funcionario f = funcionarioPorId(id);
        if (f == null || !Dialogos.confirmar(view, "Desativar funcionário",
                f.getNome() + " não vai mais conseguir entrar no sistema. O histórico dele continua guardado "
                        + "e você pode reativar quando quiser.", "Desativar", true)) {
            return;
        }
        try {
            funcionarios.desativar(id);
            atualizarFuncionarios();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    private void reativarFuncionario(int id) {
        try {
            funcionarios.reativar(id);
            atualizarFuncionarios();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    // As atualizações das listas consultam o banco na thread de fundo (Fundo) e só mexem na tela na EDT.
    private record Resumo(List<Sessao> ativas, BigDecimal faturamentoHoje, int reservasVencidas, boolean acessoAtivo) {
    }

    private record Agenda(YearMonth mes, LocalDate dia, java.util.Set<LocalDate> dias, List<Reserva> reservas) {
    }

    private final Fundo.Atualizacao<Resumo> fundoSessoes = new Fundo.Atualizacao<>();
    private final Fundo.Atualizacao<Agenda> fundoReservas = new Fundo.Atualizacao<>();
    private final Fundo.Atualizacao<List<Sessao>> fundoHistorico = new Fundo.Atualizacao<>();

    /** Busca do histórico espera o atendente parar de digitar (300 ms) antes de consultar. */
    private final Timer atrasoBusca = new Timer(300, e -> atualizarHistorico());

    private void atualizarSessoes() {
        fundoSessoes.pedir(() -> {
            if (!FuncionariosModel.logadoAindaPodeEntrar()) {
                return new Resumo(List.of(), BigDecimal.ZERO, 0, false);
            }
            model.recarregarDispositivosSePreciso();
            int vencidas = model.marcarReservasVencidas(); // reserva que acabou sem o cliente vir: não compareceu
            List<Sessao> ativas = model.getSessoesAtivas();
            // o total recebido no dia é informação do gerente (o atendente não vê)
            return new Resumo(ativas, gerente ? model.getFaturamentoHoje() : BigDecimal.ZERO, vencidas, true);
        }, r -> {
            if (!r.acessoAtivo()) {
                acessoEncerrado();
                return;
            }
            view.getPainelSessoes().atualizarSessoes(r.ativas());
            view.getPainelSessoes().atualizarResumo(r.ativas().size(), r.faturamentoHoje());
            if (r.reservasVencidas() > 0) {
                atualizarReservas();
            }
        });
    }

    private void atualizarReservas() {
        YearMonth mes = mesAtual;
        LocalDate dia = diaSelecionado;
        fundoReservas.pedir(() -> new Agenda(mes, dia, model.getDiasComReserva(mes), model.getReservasDoDia(dia)), a -> {
            view.getPainelReservas().atualizarCalendario(a.mes(), a.dia(), a.dias());
            view.getPainelReservas().atualizarReservasDoDia(a.dia(), a.reservas());
        });
    }

    private void atualizarHistorico() {
        var periodo = view.getPainelHistorico().getPeriodoSelecionado();
        String texto = view.getPainelHistorico().getTextoBusca();
        fundoHistorico.pedir(() -> model.filtrarHistorico(periodo, texto),
                lista -> view.getPainelHistorico().atualizarHistorico(lista));
    }

    // ---------- Sessões ----------

    private void novaSessao() {
        if (model.getClientes().isEmpty()) {
            Dialogos.info(view, "Cadastre um cliente antes de iniciar uma sessão.");
            view.mostrarTela(JanelaPrincipal.CADASTROS);
            return;
        }
        // uma consulta só: quem está ocupado vale para o aviso e para os cartões do seletor
        java.util.Set<Dispositivo> ocupados = model.getDispositivosOcupados();
        if (model.getDispositivos().stream().allMatch(ocupados::contains)) {
            Dialogos.info(view, "Todos os dispositivos estão em uso no momento.");
            return;
        }
        Dialogos.EscolhaSessao r = Dialogos.pedirNovaSessao(view, model.getClientes(), model.getDispositivos(), ocupados::contains);
        if (r == null) {
            return;
        }
        try {
            model.iniciarSessao(r.cliente(), r.dispositivo(), r.minutos());
            atualizarSessoes();
            atualizarReservas(); // a reserva do cliente pode ter virado esta sessão
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    private void encerrarSessao(String id) {
        Sessao sessao = model.getSessoesAtivas().stream().filter(s -> s.getId().equals(id)).findFirst().orElse(null);
        if (sessao == null) {
            return;
        }
        FormEncerrarSessao form = Dialogos.confirmarEncerramento(view, sessao, model.getFormasPagamento(),
                (usarCredito, saida) -> model.previaEncerramento(id, usarCredito, saida), gerente);
        if (form == null) {
            return;
        }
        String forma = form.getFormaPagamento();
        boolean usarCredito = form.isUsarCredito();
        LocalDateTime fimMostrado = form.getFimMostrado();
        if (!gerente && fimMostrado.isBefore(Relogio.agora().minusMinutes(Regras.TOLERANCIA_CORRECAO_MINUTOS - 5))) {
            Dialogos.info(view, "A janela de encerramento ficou aberta muito tempo e o valor mudou. "
                    + "Clique em Encerrar sessão de novo para ver o valor atualizado.");
            return;
        }
        // o cartão some com animação e só então a sessão é encerrada e as telas atualizadas
        view.getPainelSessoes().animarSaida(id, () -> {
            try {
                PreviaEncerramento r = model.encerrarSessao(id, forma, usarCredito, fimMostrado);
                if (r.getCobranca().getMinutosCredito() > 0) {
                    Dialogos.sucesso(view, sessao.getCliente().getNome() + " ficou com " + r.getCobranca().getMinutosCredito()
                            + " min de crédito em " + sessao.getDispositivo().getTipo().getRotulo()
                            + " (vale 3 meses). Dá para usar ao encerrar a próxima sessão.");
                }
            } catch (IllegalArgumentException | IllegalStateException ex) {
                Dialogos.erro(view, ex.getMessage());
            } finally {
                atualizarSessoes();
                atualizarHistorico();
            }
        });
    }

    private void adicionarJogador(String id) {
        List<Sessao> ativas = model.getSessoesAtivas();
        Sessao sessao = ativas.stream().filter(s -> s.getId().equals(id)).findFirst().orElse(null);
        if (sessao == null) {
            return;
        }
        // só quem não está jogando agora (nem como titular, nem como acompanhante)
        java.util.Set<String> ocupados = new java.util.HashSet<>();
        for (Sessao s : ativas) {
            ocupados.add(s.getCliente().getNome());
            ocupados.addAll(s.getJogadores());
        }
        List<Cliente> livres = model.getClientes().stream().filter(c -> !ocupados.contains(c.getNome())).toList();
        if (livres.isEmpty()) {
            Dialogos.info(view, "Todos os clientes cadastrados já estão jogando. Cadastre o amigo em Cadastros.");
            return;
        }
        Cliente amigo = Dialogos.escolherJogador(view, sessao.getDispositivo().getNome(), livres);
        if (amigo == null) {
            return;
        }
        try {
            model.adicionarJogador(id, amigo);
            atualizarSessoes();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    private void maisTempo(String id) {
        Sessao sessao = model.getSessoesAtivas().stream().filter(s -> s.getId().equals(id)).findFirst().orElse(null);
        if (sessao == null || sessao.getPrevisto() == null) {
            return;
        }
        Integer minutos = Dialogos.pedirMaisTempo(view, sessao);
        if (minutos == null) {
            return;
        }
        try {
            LocalDateTime novo = model.acrescentarTempo(id, minutos);
            atualizarSessoes();
            Dialogos.sucesso(view, sessao.getCliente().getNome() + " agora joga até " + novo.toLocalTime().withSecond(0) + ".");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    // ---------- Reservas ----------

    private void registrarReserva() {
        if (model.getClientes().isEmpty()) {
            Dialogos.info(view, "Cadastre um cliente antes de registrar uma reserva.");
            return;
        }
        Dialogos.EscolhaReserva r = Dialogos.pedirReserva(view, model.getClientes(), model.getDispositivos(), diaSelecionado,
                model.getFormasPagamento());
        if (r == null) {
            return;
        }
        LocalDateTime quando = LocalDateTime.of(diaSelecionado, r.hora());
        boolean ignorarAviso = false;
        while (true) {
            try {
                model.registrarReserva(r.cliente(), r.dispositivo(), quando, r.minutos(), r.formaEntrada(), ignorarAviso);
                atualizarReservas();
                if (r.formaEntrada() != null) {
                    Dialogos.sucesso(view, "Reserva registrada com a entrada paga em " + r.formaEntrada() + ".");
                }
                return;
            } catch (AvisoReserva aviso) {
                if (!Dialogos.confirmar(view, "Reservar mesmo assim?", aviso.getMessage()
                        + " Se reservar, combine com o cliente atual para liberar o equipamento antes do horário.",
                        "Reservar mesmo assim", false)) {
                    return;
                }
                ignorarAviso = true;
            } catch (IllegalArgumentException | IllegalStateException ex) {
                Dialogos.erro(view, ex.getMessage());
                return;
            }
        }
    }

    private void cancelarReserva() {
        Reserva r = escolherReservaDoDia("Cancelar reserva", "Selecione a reserva que deseja cancelar:", "Continuar");
        if (r == null) {
            return;
        }
        if (!r.getDataHora().isAfter(Relogio.agora())) {
            // o horário já passou: o cliente não veio (não é cancelamento; a entrada paga fica com a loja)
            String msg = "O horário da reserva de " + r.getCliente().getNome() + " em " + r.getDispositivo().getNome()
                    + " (" + r.getDataHora().toLocalTime() + ") já passou. Marcar como NÃO COMPARECEU? "
                    + "Se ele pagou entrada, ela fica com a loja.";
            if (Dialogos.confirmar(view, "Não compareceu", msg, "Não compareceu", true)) {
                try {
                    model.marcarNaoCompareceu(r);
                } catch (IllegalStateException ex) {
                    Dialogos.erro(view, ex.getMessage());
                }
                atualizarReservas();
            }
            return;
        }
        String msg = "Cancelar a reserva de " + r.getCliente().getNome() + " em " + r.getDispositivo().getNome()
                + " às " + r.getDataHora().toLocalTime() + "?";
        if (Dialogos.confirmar(view, "Cancelar reserva", msg, "Cancelar reserva", true)) {
            try {
                model.cancelarReserva(r);
            } catch (IllegalStateException ex) {
                Dialogos.erro(view, ex.getMessage());
            }
            atualizarReservas();
        }
    }

    private void alterarReserva() {
        Reserva r = escolherReservaDoDia("Alterar reserva", "Selecione a reserva que deseja alterar:", "Continuar");
        if (r == null) {
            return;
        }
        LocalTime novo = Dialogos.pedirHorario(view, r.getDataHora().toLocalTime());
        if (novo == null) {
            return;
        }
        boolean ignorarAviso = false;
        while (true) {
            try {
                model.alterarReserva(r, LocalDateTime.of(diaSelecionado, novo), ignorarAviso);
                atualizarReservas();
                return;
            } catch (AvisoReserva aviso) {
                if (!Dialogos.confirmar(view, "Alterar mesmo assim?", aviso.getMessage(), "Alterar mesmo assim", false)) {
                    return;
                }
                ignorarAviso = true;
            } catch (IllegalArgumentException | IllegalStateException ex) {
                Dialogos.erro(view, ex.getMessage());
                return;
            }
        }
    }

    private Reserva escolherReservaDoDia(String titulo, String mensagem, String textoConfirmar) {
        List<Reserva> doDia = model.getReservasDoDia(diaSelecionado);
        if (doDia.isEmpty()) {
            Dialogos.info(view, "Não há reservas em " + Formatador.dataExtenso(diaSelecionado) + ".");
            return null;
        }
        return Dialogos.escolherReserva(view, titulo, mensagem, textoConfirmar, doDia);
    }

    // ---------- Clube Geeks ----------

    private void buscarClienteDoClube() {
        String termo = view.getPainelClube().getTermoBusca();
        if (termo.isBlank()) {
            return;
        }
        List<Cliente> achados = model.buscarClientes(termo);
        clienteDoClube = achados.size() == 1 ? achados.get(0)
                : achados.size() > 1 ? Dialogos.escolherCliente(view, termo.trim(), achados) : null;
        if (achados.isEmpty()) {
            view.getPainelClube().mostrarNaoEncontrado(termo.trim());
        } else if (clienteDoClube != null) {
            mostrarClienteDoClube();
        }
    }

    private void assinarPlano(Plano plano) {
        if (clienteDoClube == null) {
            return;
        }
        model.recarregarDispositivos(); // relê a mensalidade (o gerente pode ter mudado em outro computador)
        BigDecimal mensalidade = model.getMensalidadeClube();
        view.getPainelClube().atualizarPreco(mensalidade);
        if (mensalidade == null) {
            Dialogos.erro(view, "O plano \"Clube Geeks\" não está cadastrado no banco. Avise o gerente.");
            return;
        }
        String msg = "Mensalidade do " + plano.getNome() + " para " + clienteDoClube.getNome() + ".";
        String forma = Dialogos.pedirPagamento(view, "Assinar clube", msg, mensalidade, model.getFormasPagamento(), "Assinar");
        if (forma != null) {
            model.assinarPlano(clienteDoClube, plano, forma);
            mostrarClienteDoClube();
            Dialogos.sucesso(view, clienteDoClube.getNome() + " agora faz parte do Clube Geeks!");
        }
    }

    /** Mostra o cliente escolhido no Clube (com até quando vai o plano) e atualiza a lista de quem está vencendo. */
    private void mostrarClienteDoClube() {
        view.getPainelClube().mostrarCliente(clienteDoClube, model.clubeAte(clienteDoClube));
        view.getPainelClube().atualizarVencendo(model.clubeVencendo(7));
    }

    private void cancelarAssinatura() {
        if (clienteDoClube == null || clienteDoClube.getPlano() == Plano.NENHUM) {
            return;
        }
        if (!gerente) {
            Dialogos.info(view, "Só o gerente pode cancelar a assinatura do Clube.");
            return;
        }
        if (Dialogos.confirmar(view, "Cancelar assinatura", "Cancelar a assinatura de " + clienteDoClube.getNome() + "?",
                "Cancelar assinatura", true)) {
            model.assinarPlano(clienteDoClube, Plano.NENHUM);
            mostrarClienteDoClube();
        }
    }

    // ---------- Cadastro ----------

    private void salvarCadastro() {
        try {
            var p = view.getPainelCadastro();
            Cliente novo = model.cadastrarCliente(p.getNome(), p.getNascimento(), p.getTelefone(), p.getCpf(), p.isSemCpf(),
                    p.getResponsavel(), p.getCpfResponsavel(), p.isResponsavelSemCpf(), p.getTelefoneResponsavel(),
                    p.getParentesco());
            boolean escolherPlano = view.getPainelCadastro().isEscolherPlano();
            view.getPainelCadastro().limparCampos();
            Dialogos.sucesso(view, "Cliente " + novo.getNome() + " cadastrado com sucesso!");
            if (escolherPlano) {
                clienteDoClube = novo;
                mostrarClienteDoClube();
                view.mostrarTela(JanelaPrincipal.CLUBE);
            }
        } catch (IllegalArgumentException ex) {
            Dialogos.erro(view, ex.getMessage());
        }
    }

    /** Dispara uma ação sempre que o texto de um campo muda. */
    private static class AoDigitar implements DocumentListener {
        private final Runnable acao;

        AoDigitar(Runnable acao) {
            this.acao = acao;
        }

        @Override
        public void insertUpdate(DocumentEvent e) {
            acao.run();
        }

        @Override
        public void removeUpdate(DocumentEvent e) {
            acao.run();
        }

        @Override
        public void changedUpdate(DocumentEvent e) {
            acao.run();
        }
    }
}
