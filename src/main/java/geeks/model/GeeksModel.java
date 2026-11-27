package geeks.model;

import geeks.dados.AssinaturaDAO;
import geeks.dados.ClienteDAO;
import geeks.dados.CreditoDAO;
import geeks.dados.EquipamentoDAO;
import geeks.dados.ErroBanco;
import geeks.dados.PagamentoDAO;
import geeks.dados.ReservaDAO;
import geeks.dados.SessaoDAO;
import geeks.dados.Transacao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Regras de negócio do sistema Geeks, agora com os dados no MySQL (via DAOs/JDBC).
 * As assinaturas públicas são as mesmas usadas pelo GeeksController e pelas telas.
 * Erros de regra: IllegalArgumentException/IllegalStateException (mensagem para a tela).
 * Erros de banco: ErroBanco (mensagem clara, mostrada pelo tratador global do MainGeeks).
 */
public class GeeksModel {
    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(GeeksModel.class.getName());
    private final ClienteDAO clienteDAO = new ClienteDAO();
    private final EquipamentoDAO equipamentoDAO = new EquipamentoDAO();
    private final SessaoDAO sessaoDAO = new SessaoDAO();
    private final ReservaDAO reservaDAO = new ReservaDAO();
    private final AssinaturaDAO assinaturaDAO = new AssinaturaDAO();
    private final PagamentoDAO pagamentoDAO = new PagamentoDAO();
    private final CreditoDAO creditoDAO = new CreditoDAO();

    /**
     * Equipamentos utilizáveis. Listas imutáveis trocadas inteiras ao recarregar: a tela (EDT) e a
     * thread de fundo podem ler ao mesmo tempo sem ver a lista pela metade.
     */
    private volatile List<Dispositivo> dispositivos = List.of();
    /** Todos os equipamentos por id, inclusive em manutenção (reservas e histórico deles continuam visíveis). */
    private volatile Map<Integer, Dispositivo> dispositivoPorId = Map.of();

    /** Plano do Clube lido junto com os equipamentos (null = linha 'Clube Geeks' não existe). */
    private volatile PlanoClube planoClube;

    public GeeksModel() {
        recarregarDispositivos();
    }

    /** Mensalidade do Clube para mostrar na tela (null = plano não cadastrado no banco). */
    public BigDecimal getMensalidadeClube() {
        PlanoClube p = planoClube;
        return p == null ? null : p.mensalidade();
    }

    // ---------- Clientes ----------

    /**
     * Cadastra o cliente com a data de nascimento e, se houver, o responsável (nome, CPF, telefone,
     * parentesco). Menor de 18 anos exige responsável com nome e CPF válido.
     */
    public Cliente cadastrarCliente(String nome, String nascimentoTxt, String telefone, String cpf,
                                    String respNome, String respCpf, String respTelefone, String respParentesco) {
        DadosCliente d = validarCliente(nome, nascimentoTxt, telefone, cpf, respNome, respCpf, respTelefone, respParentesco);
        LocalDate hoje = LocalDate.now();
        return Transacao.executar(c -> {
            if (clienteDAO.existeCpf(c, d.cpf())) {
                throw new IllegalArgumentException("Já existe um cliente cadastrado com esse CPF.");
            }
            int id = clienteDAO.inserir(c, d.nome(), d.nascimento(), d.tel(), d.cpf());
            if (d.temResponsavel()) {
                clienteDAO.inserirResponsavel(c, id, d.rNome(), d.rCpf(), d.rTel(), d.rPar());
            }
            return clienteDAO.porId(c, id, hoje).orElseThrow();
        });
    }

    /**
     * Corrige o cadastro (nome, nascimento, telefone e responsável). O CPF não muda: é a identidade
     * do cliente. As mesmas regras do cadastro valem aqui.
     */
    public Cliente atualizarCliente(int idCliente, String nome, String nascimentoTxt, String telefone,
                                    String respNome, String respCpf, String respTelefone, String respParentesco) {
        LocalDate hoje = LocalDate.now();
        Cliente atual = Transacao.consultar(c -> clienteDAO.porId(c, idCliente, hoje).orElse(null));
        if (atual == null) {
            throw new IllegalArgumentException("Cliente não encontrado.");
        }
        DadosCliente d = validarCliente(nome, nascimentoTxt, telefone, atual.getCpf(), respNome, respCpf, respTelefone, respParentesco);
        return Transacao.executar(c -> {
            clienteDAO.atualizar(c, idCliente, d.nome(), d.nascimento(), d.tel());
            if (d.temResponsavel()) {
                clienteDAO.salvarResponsavel(c, idCliente, d.rNome(), d.rCpf(), d.rTel(), d.rPar());
            }
            return clienteDAO.porId(c, idCliente, hoje).orElseThrow();
        });
    }

    /** Dados do cliente já conferidos (mesmas regras para cadastrar e editar). */
    private record DadosCliente(String nome, LocalDate nascimento, String tel, String cpf, boolean temResponsavel,
                                String rNome, String rCpf, String rTel, String rPar) {
    }

    private DadosCliente validarCliente(String nome, String nascimentoTxt, String telefone, String cpf,
                                        String respNome, String respCpf, String respTelefone, String respParentesco) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("Informe o nome do cliente.");
        }
        if (nome.trim().length() > 100) {
            throw new IllegalArgumentException("O nome pode ter no máximo 100 caracteres.");
        }
        LocalDate hoje = LocalDate.now();
        LocalDate nascimento = lerData(nascimentoTxt);
        if (nascimento == null || nascimento.isAfter(hoje) || nascimento.isBefore(hoje.minusYears(120))) {
            throw new IllegalArgumentException("Informe a data de nascimento no formato dd/mm/aaaa (ex.: 15/03/2010).");
        }
        String cpfNumeros = cpf == null ? "" : cpf.replaceAll("\\D", "");
        if (!cpfValido(cpfNumeros)) {
            throw new IllegalArgumentException("CPF inválido.");
        }
        String tel = telefone == null ? "" : telefone.trim();
        int digitosTel = tel.replaceAll("\\D", "").length();
        if (tel.length() > 20 || (digitosTel > 0 && digitosTel < 10)) {
            throw new IllegalArgumentException("Telefone inválido: informe o DDD e o número (10 ou 11 dígitos).");
        }
        boolean menor = nascimento.plusYears(18).isAfter(hoje);
        String rNome = respNome == null ? "" : respNome.trim();
        String rCpf = respCpf == null ? "" : respCpf.replaceAll("\\D", "");
        String rTel = respTelefone == null ? "" : respTelefone.trim();
        String rPar = respParentesco == null ? "" : respParentesco.trim();
        boolean temResponsavel = !rNome.isEmpty() || !rCpf.isEmpty();
        if (menor && !temResponsavel) {
            throw new IllegalArgumentException("Clientes menores de 18 anos precisam de um responsável (nome e CPF).");
        }
        if (temResponsavel) {
            if (rNome.isEmpty() || rNome.length() > 100) {
                throw new IllegalArgumentException("Informe o nome do responsável (até 100 caracteres).");
            }
            if (!cpfValido(rCpf)) {
                throw new IllegalArgumentException("CPF do responsável inválido.");
            }
            if (rCpf.equals(cpfNumeros)) {
                throw new IllegalArgumentException("O CPF do responsável não pode ser o mesmo do cliente.");
            }
            String telDig = tel.replaceAll("\\D", "");
            if (!telDig.isEmpty() && telDig.equals(rTel.replaceAll("\\D", ""))) {
                throw new IllegalArgumentException("O telefone do responsável não pode ser o mesmo do cliente.");
            }
            int digitosRTel = rTel.replaceAll("\\D", "").length();
            if (rTel.length() > 20 || (digitosRTel > 0 && digitosRTel < 10)) {
                throw new IllegalArgumentException("Telefone do responsável inválido: informe o DDD e o número.");
            }
            if (rPar.length() > 50) {
                throw new IllegalArgumentException("Parentesco grande demais (até 50 caracteres).");
            }
        }
        return new DadosCliente(nome.trim(), nascimento, tel, cpfNumeros, temResponsavel, rNome, rCpf, rTel, rPar);
    }

    /** dd/mm/aaaa, d/m/aaaa ou só os 8 números (ddmmaaaa). null se inválida. */
    static LocalDate lerData(String txt) {
        if (txt == null) {
            return null;
        }
        String t = txt.trim();
        try {
            if (t.matches("\\d{8}")) {
                return LocalDate.of(Integer.parseInt(t.substring(4)), Integer.parseInt(t.substring(2, 4)),
                        Integer.parseInt(t.substring(0, 2)));
            }
            String[] p = t.split("[/.-]");
            if (p.length == 3 && p[2].length() == 4) {
                return LocalDate.of(Integer.parseInt(p[2]), Integer.parseInt(p[1]), Integer.parseInt(p[0]));
            }
        } catch (RuntimeException e) {
            return null; // dia/mês inexistente (ex.: 31/02)
        }
        return null;
    }

    /** Formas de pagamento cadastradas no banco (Dinheiro, PIX, Débito, Crédito...). */
    public List<String> getFormasPagamento() {
        return Transacao.consultar(pagamentoDAO::formas);
    }

    /** Assinatura do Clube vencendo (ou vencida há pouco), para a loja cobrar a renovação. */
    public record ClubeVencendo(Cliente cliente, LocalDate fim) {
        public long diasParaVencer() {
            return java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), fim);
        }
    }

    /** Assinaturas ativas que vencem nos próximos {@code dias} ou venceram nos últimos {@code dias}. */
    public List<ClubeVencendo> clubeVencendo(int dias) {
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> {
            Map<Integer, Cliente> clientes = clientesPorId(c, hoje);
            List<ClubeVencendo> l = new ArrayList<>();
            for (Object[] r : assinaturaDAO.vencendo(c, hoje.minusDays(dias), hoje.plusDays(dias))) {
                Cliente cl = clientes.get((int) r[0]);
                if (cl != null) {
                    l.add(new ClubeVencendo(cl, (LocalDate) r[1]));
                }
            }
            return l;
        });
    }

    /** Último dia do Clube do cliente (null = não assina ou cancelou). */
    public LocalDate clubeAte(Cliente cliente) {
        return Transacao.consultar(c -> assinaturaDAO.fimDaAtiva(c, cliente.getIdCliente()));
    }

    /** Ficha completa do cliente (janela "Dados do usuário"); null se não existir. */
    public FichaCliente getFicha(int idCliente) {
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> {
            Optional<Cliente> cl = clienteDAO.porId(c, idCliente, hoje);
            if (cl.isEmpty()) {
                return null;
            }
            Map<String, Object> f = clienteDAO.ficha(c, idCliente);
            LocalDate clubeAte = (LocalDate) f.get("clubeAte");
            if (clubeAte != null && clubeAte.isBefore(hoje)) {
                clubeAte = null; // vencida: não está em dia
            }
            return new FichaCliente(cl.get(), (String) f.get("respNome"), (String) f.get("respParentesco"),
                    (String) f.get("respCpf"), (String) f.get("respTelefone"), clubeAte,
                    creditoDAO.saldo(c, idCliente, hoje), (LocalDateTime) f.get("cadastro"),
                    f.get("sessoes") == null ? 0 : (Long) f.get("sessoes"), (LocalDateTime) f.get("ultimaVisita"));
        });
    }

    /** Busca para o Clube: por CPF (11 números) um cliente; por nome, todos os parecidos (para escolher). */
    public List<Cliente> buscarClientes(String termo) {
        if (termo == null || termo.isBlank()) {
            return List.of();
        }
        String numeros = termo.replaceAll("\\D", "");
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> numeros.length() == 11
                ? clienteDAO.porCpf(c, numeros, hoje).map(List::of).orElse(List.of())
                : clienteDAO.listarPorParteDoNome(c, termo.trim(), hoje));
    }

    /** Busca por CPF (somente números) ou por parte do nome. */
    public Cliente buscarCliente(String termo) {
        if (termo == null || termo.isBlank()) {
            return null;
        }
        String numeros = termo.replaceAll("\\D", "");
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> {
            Optional<Cliente> r = numeros.length() == 11
                    ? clienteDAO.porCpf(c, numeros, hoje)
                    : clienteDAO.porParteDoNome(c, termo.trim(), hoje);
            return r.orElse(null);
        });
    }

    /**
     * Assinar (Plano.CLUBE) ou cancelar (Plano.NENHUM) o Clube Geeks.
     * Assinar: cria assinatura de 1 mês ou renova a ativa, e registra o pagamento da mensalidade.
     */
    public void assinarPlano(Cliente cliente, Plano plano) {
        assinarPlano(cliente, plano, Regras.FORMA_PAGAMENTO_PADRAO);
    }

    /** @param formaPagamento forma da mensalidade (Dinheiro, PIX, Débito, Crédito) */
    public void assinarPlano(Cliente cliente, Plano plano, String formaPagamento) {
        int idFuncionario = Contexto.idFuncionario();
        LocalDate hoje = LocalDate.now();
        if (plano == Plano.NENHUM) {
            Contexto.exigirGerente(); // cancelar o Clube é decisão do gerente (o estorno, se houver, é pelo Caixa)
            Transacao.executar(c -> assinaturaDAO.cancelar(c, cliente.getIdCliente()));
            cliente.setPlano(Plano.NENHUM);
            return;
        }
        Transacao.executar(c -> {
            PlanoClube clube = equipamentoDAO.planoClube(c).orElseThrow(() -> new IllegalStateException(
                    "O plano \"Clube Geeks\" não está cadastrado no banco. Avise o gerente."));
            Optional<Integer> ativa = assinaturaDAO.ativaParaAtualizar(c, cliente.getIdCliente());
            int idAssinatura;
            if (ativa.isPresent()) {
                idAssinatura = ativa.get();
                assinaturaDAO.renovar(c, idAssinatura, hoje);
            } else {
                idAssinatura = assinaturaDAO.criar(c, clube.idPlano(), cliente.getIdCliente(), hoje);
            }
            // cobra a mensalidade atual do banco (não um valor guardado na memória)
            pagamentoDAO.registrar(c, LocalDateTime.now(), clube.mensalidade(), null, PagamentoDAO.ASSINATURA,
                    idForma(c, formaPagamento), idFuncionario, null, null, idAssinatura);
            return null;
        });
        cliente.setPlano(Plano.CLUBE);
    }

    /** Forma de pagamento escolhida na tela (vazia = padrão). */
    private int idForma(Connection c, String forma) throws SQLException {
        return pagamentoDAO.idForma(c, forma == null || forma.isBlank() ? Regras.FORMA_PAGAMENTO_PADRAO : forma);
    }

    private boolean cpfValido(String cpf) {
        if (cpf.length() != 11 || cpf.chars().distinct().count() == 1) {
            return false;
        }
        return digito(cpf, 9) == cpf.charAt(9) - '0' && digito(cpf, 10) == cpf.charAt(10) - '0';
    }

    private int digito(String cpf, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (cpf.charAt(i) - '0') * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    // ---------- Sessões ----------

    /** Sessão em tempo ABERTO (livre). */
    public Sessao iniciarSessao(Cliente cliente, Dispositivo dispositivo) {
        return iniciarSessao(cliente, dispositivo, null);
    }

    /**
     * Abre sessão.
     * <ul>
     *   <li>{@code minutos == null}: tempo ABERTO (livre, sem hora para acabar; mínimo de 1 hora).</li>
     *   <li>{@code minutos > 0}: tempo FECHADO até agora + minutos.</li>
     *   <li>Se o cliente tem reserva neste equipamento "para agora", a sessão vira essa reserva:
     *       FECHADO até o fim da reserva (ou mais, se escolheu mais tempo) e a entrada paga
     *       é descontada no encerramento.</li>
     *   <li>Reserva de OUTRO cliente antes do fim (+ folga J): recusa e sugere livres do mesmo tipo.</li>
     * </ul>
     */
    public Sessao iniciarSessao(Cliente cliente, Dispositivo dispositivo, Integer minutos) {
        if (minutos != null && (minutos < 15 || minutos > 12 * 60)) {
            throw new IllegalArgumentException("Tempo fechado deve ser entre 15 minutos e 12 horas.");
        }
        int idFuncionario = Contexto.idFuncionario();
        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        int idSessao = Transacao.executar(c -> {
            travarUtilizavel(c, dispositivo.getIdEquipamento());
            if (sessaoDAO.clienteEmSessaoAtiva(c, cliente.getIdCliente())) {
                throw new IllegalStateException(cliente.getNome() + " já está em uma sessão ativa.");
            }
            Optional<ReservaDAO.Linha> daReserva = reservaDAO.doClienteParaAgora(c, dispositivo.getIdEquipamento(),
                    cliente.getIdCliente(), agora, Regras.JANELA_MINUTOS);
            LocalDateTime previsto = minutos == null ? null : agora.plusMinutes(minutos);
            if (daReserva.isPresent() && (previsto == null || previsto.isBefore(daReserva.get().fim))) {
                previsto = daReserva.get().fim; // reserva é sempre tempo FECHADO
            }
            LocalDateTime limite = previsto == null ? agora : previsto;
            Optional<ReservaDAO.Linha> prox = reservaDAO.proximaAtiva(c, dispositivo.getIdEquipamento(), agora);
            if (prox.isPresent() && prox.get().idCliente != cliente.getIdCliente()
                    && prox.get().inicio.isBefore(limite.plusMinutes(Regras.JANELA_MINUTOS))) {
                List<String> livres = equipamentoDAO.livresMesmoTipo(c, dispositivo.getIdEquipamento(), agora,
                        prox.get().fim, agora, Regras.JANELA_MINUTOS);
                throw new IllegalStateException("O dispositivo " + dispositivo.getNome() + " tem reserva às "
                        + prox.get().inicio.toLocalTime() + "." + sugestao(livres));
            }
            try {
                TipoTempo tipo = previsto == null ? TipoTempo.ABERTO : TipoTempo.FECHADO;
                // preço da hora lido agora do banco (a lista da tela pode ser de antes de uma mudança de preço)
                int id = sessaoDAO.abrir(c, tipo.name(), agora, previsto, equipamentoDAO.valorHora(c, dispositivo.getIdEquipamento()),
                        dispositivo.getIdEquipamento(), idFuncionario, cliente.getIdCliente());
                if (daReserva.isPresent()) {
                    reservaDAO.vincularSessao(c, daReserva.get().idReserva, id);
                }
                equipamentoDAO.definirStatus(c, dispositivo.getIdEquipamento(), "EM_USO");
                return id;
            } catch (SQLException e) {
                if (String.valueOf(e.getMessage()).contains("uq_sessao_equipamento_em_uso")) {
                    throw new IllegalStateException("O dispositivo " + dispositivo.getNome() + " já está em uso.");
                }
                throw e;
            }
        });
        return getSessoesAtivas().stream().filter(s -> s.getIdSessao() == idSessao).findFirst().orElse(null);
    }

    /**
     * Acrescenta um jogador à sessão (ex.: amigos no mesmo console). Quem paga continua sendo o
     * titular; o preço é por equipamento. Respeita o máximo de jogadores do tipo e não deixa o
     * cliente estar em duas sessões ao mesmo tempo.
     */
    public void adicionarJogador(String idSessao, Cliente cliente) {
        int id = idNumerico(idSessao, "S");
        Transacao.executar(c -> {
            SessaoDAO.Linha s = sessaoDAO.travarAtiva(c, id);
            if (sessaoDAO.clienteEmSessaoAtiva(c, cliente.getIdCliente())) {
                throw new IllegalStateException(cliente.getNome() + " já está em uma sessão ativa.");
            }
            if (sessaoDAO.participantes(c, id) >= s.maxParticipantes) {
                Dispositivo d = dispositivoPorId.get(s.idEquipamento);
                throw new IllegalStateException((d == null ? "Esse equipamento" : d.getNome()) + " aceita no máximo "
                        + s.maxParticipantes + (s.maxParticipantes == 1 ? " jogador." : " jogadores."));
            }
            sessaoDAO.adicionarJogador(c, id, cliente.getIdCliente());
            return null;
        });
    }

    /** Trava o equipamento e recusa se estiver em manutenção (a tela pode estar desatualizada). */
    private void travarUtilizavel(Connection c, int idEquipamento) throws SQLException {
        if ("INDISPONIVEL".equals(equipamentoDAO.statusTravando(c, idEquipamento))) {
            Dispositivo d = dispositivoPorId.get(idEquipamento);
            throw new IllegalStateException((d == null ? "Esse equipamento" : d.getNome()) + " está em manutenção.");
        }
    }

    /** Relê a lista de equipamentos (depois de cadastrar ou mudar manutenção na tela Loja). */
    public void recarregarDispositivos() {
        List<List<Dispositivo>> novos = Transacao.consultar(c -> {
            planoClube = equipamentoDAO.planoClube(c).orElse(null);
            return List.of(equipamentoDAO.listarUtilizaveis(c), equipamentoDAO.listarTodosDispositivos(c));
        });
        Map<Integer, Dispositivo> porId = new HashMap<>();
        for (Dispositivo d : novos.get(1)) {
            porId.put(d.getIdEquipamento(), d);
        }
        List<Dispositivo> uteis = new ArrayList<>();
        for (Dispositivo d : novos.get(0)) {
            uteis.add(porId.get(d.getIdEquipamento())); // mesma instância nas duas listas
        }
        dispositivoPorId = Map.copyOf(porId);
        dispositivos = List.copyOf(uteis);
    }

    private static String sugestao(List<String> livres) {
        return livres.isEmpty() ? " Não há outro equipamento do mesmo tipo livre."
                : " Livres do mesmo tipo: " + String.join(", ", livres) + ".";
    }

    /**
     * Prévia do encerramento AGORA (para a janela de confirmação): tempo usado, hora grátis,
     * crédito usado/gerado, entrada já paga na reserva e o valor a pagar. Não grava nada.
     */
    public PreviaEncerramento previaEncerramento(String id, boolean usarCredito) {
        return previaEncerramento(id, usarCredito, null);
    }

    /**
     * @param saidaReal horário real em que o cliente saiu (sessão esquecida aberta); null = agora.
     *                  Só o gerente pode informar (é correção de cobrança).
     */
    public PreviaEncerramento previaEncerramento(String id, boolean usarCredito, LocalDateTime saidaReal) {
        int idSessao = idNumerico(id, "S");
        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        if (saidaReal != null) {
            Contexto.exigirGerente();
        }
        return Transacao.consultar(c -> {
            SessaoDAO.Linha s = sessaoDAO.travarAtiva(c, idSessao);
            LocalDateTime fim = saidaReal == null ? agora : validarSaida(saidaReal, s.inicio, agora);
            return calcularEncerramento(c, s, fim, usarCredito);
        });
    }

    /**
     * Acrescenta tempo a uma sessão de TEMPO FECHADO (o cliente quer jogar mais). Conta a partir do
     * fim combinado (ou de agora, se ele já passou). Recusa se bater na reserva de outro cliente.
     * @return o novo horário de fim
     */
    public LocalDateTime acrescentarTempo(String id, int minutos) {
        if (minutos < 15 || minutos > 8 * 60) {
            throw new IllegalArgumentException("Escolha de 15 minutos a 8 horas.");
        }
        int idSessao = idNumerico(id, "S");
        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        return Transacao.executar(c -> {
            SessaoDAO.Linha s = sessaoDAO.travarAtiva(c, idSessao);
            if (s.previsto == null) {
                throw new IllegalStateException("Sessão de tempo livre não precisa de mais tempo: ela segue até ser encerrada.");
            }
            equipamentoDAO.travar(c, s.idEquipamento);
            LocalDateTime base = s.previsto.isAfter(agora) ? s.previsto : agora;
            LocalDateTime novo = base.plusMinutes(minutos);
            Optional<ReservaDAO.Linha> prox = reservaDAO.proximaAtiva(c, s.idEquipamento, agora);
            if (prox.isPresent() && prox.get().idCliente != s.idCliente
                    && prox.get().inicio.isBefore(novo.plusMinutes(Regras.JANELA_MINUTOS))) {
                Dispositivo d = dispositivoPorId.get(s.idEquipamento);
                List<String> livres = equipamentoDAO.livresMesmoTipo(c, s.idEquipamento, agora, novo, agora, Regras.JANELA_MINUTOS);
                throw new IllegalStateException("Não dá para acrescentar: " + (d == null ? "o equipamento" : d.getNome())
                        + " tem reserva às " + prox.get().inicio.toLocalTime() + "." + sugestao(livres));
            }
            sessaoDAO.definirPrevisto(c, idSessao, novo);
            return novo;
        });
    }

    /**
     * Reserva em que o cliente não veio: status NAO_COMPARECEU (não é cancelamento; a entrada paga,
     * se houver, fica com a loja). Só depois do horário de início.
     */
    public void marcarNaoCompareceu(Reserva reserva) {
        if (reserva.getDataHora().isAfter(LocalDateTime.now())) {
            throw new IllegalStateException("A reserva ainda não começou. Para desistir antes do horário, use Cancelar.");
        }
        Transacao.executar(c -> {
            if (reservaDAO.marcarNaoCompareceu(c, reserva.getIdReserva()) != 1) {
                throw new IllegalStateException("Essa reserva não está mais ativa.");
            }
            return null;
        });
    }

    private static LocalDateTime validarSaida(LocalDateTime saida, LocalDateTime inicio, LocalDateTime agora) {
        LocalDateTime s = saida.truncatedTo(ChronoUnit.SECONDS);
        if (s.isAfter(agora)) {
            throw new IllegalArgumentException("O horário de saída não pode estar no futuro.");
        }
        if (s.isBefore(inicio)) {
            throw new IllegalArgumentException("O horário de saída é antes do início da sessão ("
                    + inicio.toLocalTime().withSecond(0) + ").");
        }
        return s;
    }

    /**
     * Encerra a sessão numa única transação: trava a sessão, grava fim e valor, a hora grátis
     * do Clube usada, o crédito usado (abatido do saldo), os pagamentos (grátis = valor 0 sem
     * forma; o resto na forma escolhida, já descontada a entrada da reserva) e o crédito do
     * tempo pago e não usado. Em qualquer falha, nada fica gravado (rollback).
     */
    public PreviaEncerramento encerrarSessao(String id, String formaPagamento, boolean usarCredito) {
        return encerrarSessao(id, formaPagamento, usarCredito, null);
    }

    /**
     * @param fimMostrado o horário de fim da prévia que o atendente viu e cobrou (null = agora). Usar o
     *                    mesmo horário garante que o valor gravado é o valor mostrado na janela.
     */
    public PreviaEncerramento encerrarSessao(String id, String formaPagamento, boolean usarCredito, LocalDateTime fimMostrado) {
        int idSessao = idNumerico(id, "S");
        int idFuncionario = Contexto.idFuncionario();
        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime fim = fimMostrado == null || fimMostrado.isAfter(agora) ? agora : fimMostrado;
        // saída bem antes de agora = correção de sessão esquecida aberta: só o gerente, e fica registrado quem fez
        boolean correcao = fim.isBefore(agora.minusMinutes(Regras.TOLERANCIA_CORRECAO_MINUTOS));
        if (correcao) {
            Contexto.exigirGerente();
        }
        return Transacao.executar(c -> {
            if (correcao) {
                validarSaida(fim, sessaoDAO.travarAtiva(c, idSessao).inicio, agora);
            }
            PreviaEncerramento r = encerrar(c, idSessao, fim, idFuncionario, formaPagamento, usarCredito);
            if (correcao) {
                sessaoDAO.definirFimCorrigidoPor(c, idSessao, idFuncionario);
            }
            return r;
        });
    }

    /** Encerramento em uma conexão já em transação (usado também pelos testes). */
    public void encerrar(Connection c, int idSessao, LocalDateTime fim, int idFuncionario) throws SQLException {
        encerrar(c, idSessao, fim, idFuncionario, Regras.FORMA_PAGAMENTO_PADRAO, false);
    }

    public PreviaEncerramento encerrar(Connection c, int idSessao, LocalDateTime fim, int idFuncionario,
                                       String formaPagamento, boolean usarCredito) throws SQLException {
        SessaoDAO.Linha s = sessaoDAO.travarAtiva(c, idSessao);
        PreviaEncerramento r = calcularEncerramento(c, s, fim, usarCredito);
        Cobranca cob = r.getCobranca();
        sessaoDAO.encerrar(c, idSessao, fim, cob.getValor());
        sessaoDAO.definirGratis(c, idSessao, s.idCliente, cob.getSegundosGratis());
        if (cob.getSegundosCredito() > 0) {
            sessaoDAO.definirCredito(c, idSessao, s.idCliente, cob.getSegundosCredito());
            creditoDAO.consumir(c, s.idCliente, s.idTipo, cob.getMinutosCreditoUsados(), fim.toLocalDate());
        }
        // A sessão guarda a saída (real ou corrigida); o pagamento guarda QUANDO o dinheiro foi recebido
        // (agora). Assim, corrigir a saída de uma sessão esquecida põe o valor no caixa de hoje.
        LocalDateTime recebido = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        if (recebido.isBefore(fim)) {
            recebido = fim;
        }
        if (cob.getSegundosGratis() > 0) {
            pagamentoDAO.registrar(c, recebido, BigDecimal.ZERO.setScale(2), "SAIDA", PagamentoDAO.SESSAO, null,
                    idFuncionario, idSessao, null, null);
        }
        if (r.getAPagar().signum() > 0) {
            pagamentoDAO.registrar(c, recebido, r.getAPagar(), "SAIDA", PagamentoDAO.SESSAO,
                    idForma(c, formaPagamento), idFuncionario, idSessao, null, null);
        }
        if (cob.getMinutosCredito() > 0) {
            creditoDAO.gerar(c, s.idCliente, s.idTipo, idSessao, cob.getMinutosCredito(), fim);
        }
        equipamentoDAO.definirStatus(c, s.idEquipamento, "DISPONIVEL");
        return r;
    }

    private PreviaEncerramento calcularEncerramento(Connection c, SessaoDAO.Linha s, LocalDateTime fim,
                                                    boolean usarCredito) throws SQLException {
        LocalDate dia = s.inicio.toLocalDate();
        int gratisDisponivel = 0;
        if (assinaturaDAO.emDia(c, s.idCliente, dia)) {
            gratisDisponivel = Math.max(0, Cobranca.SEGUNDOS_HORA - sessaoDAO.gratisUsadoNoDia(c, s.idCliente, dia));
        }
        int saldo = creditoDAO.saldoDoTipo(c, s.idCliente, s.idTipo, fim.toLocalDate());
        Cobranca cob = Cobranca.calcular(TipoTempo.valueOf(s.tipoTempo), s.inicio, s.previsto, fim, s.valorHora,
                gratisDisponivel, usarCredito ? saldo * 60 : 0);
        BigDecimal entrada = reservaDAO.entradaPagaDaSessao(c, s.idSessao);
        return new PreviaEncerramento(cob, saldo, entrada, fim);
    }

    /** Equipamentos com sessão em andamento (uma consulta leve, sem montar as sessões). */
    public Set<Dispositivo> getDispositivosOcupados() {
        Set<Integer> ids = Transacao.consultar(sessaoDAO::equipamentosEmUso);
        Set<Dispositivo> s = new java.util.HashSet<>();
        for (Integer id : ids) {
            Dispositivo d = dispositivoPorId.get(id);
            if (d != null) {
                s.add(d);
            }
        }
        return s;
    }

    public boolean dispositivoOcupado(Dispositivo dispositivo) {
        return getDispositivosOcupados().contains(dispositivo);
    }

    public List<Dispositivo> getDispositivosLivres() {
        Set<Dispositivo> ocupados = getDispositivosOcupados();
        return dispositivos.stream().filter(d -> !ocupados.contains(d)).collect(Collectors.toList());
    }

    public List<Sessao> getSessoesAtivas() {
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> {
            List<SessaoDAO.Linha> linhas = sessaoDAO.ativas(c);
            Map<Integer, Cliente> clientes = clientesPorId(c, hoje);
            Map<Integer, List<String>> jogadores = sessaoDAO.jogadoresAtivos(c);
            // hora grátis: duas consultas por dia de início (normalmente só hoje), não por sessão
            Map<LocalDate, Set<Integer>> emDia = new HashMap<>();
            Map<LocalDate, Map<Integer, Integer>> usado = new HashMap<>();
            List<Sessao> lista = new ArrayList<>();
            for (SessaoDAO.Linha l : linhas) {
                Cliente cl = cliente(c, clientes, l.idCliente, hoje);
                LocalDate dia = l.inicio.toLocalDate();
                if (!emDia.containsKey(dia)) {
                    emDia.put(dia, assinaturaDAO.emDiaEm(c, dia));
                    usado.put(dia, sessaoDAO.gratisUsadoNoDiaPorCliente(c, dia));
                }
                int gratis = 0;
                if (cl != null && emDia.get(dia).contains(l.idCliente)) {
                    gratis = Math.max(0, Cobranca.SEGUNDOS_HORA - usado.get(dia).getOrDefault(l.idCliente, 0));
                }
                Sessao s = montar(c, clientes, l, gratis);
                s.definirJogadores(jogadores.get(l.idSessao), l.maxParticipantes);
                lista.add(s);
            }
            return lista;
        });
    }

    /**
     * Sessões de tempo fechado que acabam em até {@code minutos} (ou já acabaram) e ainda não foram
     * avisadas. Ao devolver, marca como avisadas (o aviso aparece uma vez, em um computador).
     */
    public List<Sessao> sessoesParaAvisar(int minutos) {
        LocalDateTime limite = LocalDateTime.now().plusMinutes(minutos);
        LocalDateTime longaDesde = LocalDateTime.now().minusHours(Regras.SESSAO_LONGA_HORAS);
        // tempo fechado acabando, ou tempo livre aberto há muitas horas (sessão esquecida?)
        List<Sessao> candidatas = getSessoesAtivas().stream()
                .filter(s -> s.getPrevisto() != null ? !s.getPrevisto().isAfter(limite) : !s.getInicio().isAfter(longaDesde))
                .collect(Collectors.toList());
        if (candidatas.isEmpty()) {
            return candidatas;
        }
        return Transacao.executar(c -> {
            List<Sessao> avisar = new ArrayList<>();
            for (Sessao s : candidatas) {
                if (sessaoDAO.marcarAvisoTempo(c, s.getIdSessao())) {
                    avisar.add(s);
                }
            }
            return avisar;
        });
    }

    /** Reservas ativas (o cliente ainda não chegou) que começam nos próximos {@code minutos}. */
    public List<Reserva> reservasChegando(int minutos) {
        LocalDateTime agora = LocalDateTime.now();
        LocalDate hoje = agora.toLocalDate();
        return Transacao.consultar(c -> {
            Map<Integer, Cliente> clientes = clientesPorId(c, hoje);
            List<Reserva> lista = new ArrayList<>();
            for (ReservaDAO.Linha l : reservaDAO.ativasNoPeriodo(c, agora, agora.plusMinutes(minutos))) {
                Dispositivo d = dispositivo(l.idEquipamento);
                Cliente cl = cliente(c, clientes, l.idCliente, hoje);
                if (d != null && cl != null) {
                    lista.add(new Reserva(l.idReserva, cl, d, l.inicio, l.fim));
                }
            }
            return lista;
        });
    }

    /** Total recebido hoje (todos os pagamentos com data de hoje). */
    public BigDecimal getFaturamentoHoje() {
        Contexto.exigirGerente();
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> pagamentoDAO.total(c, hoje.atStartOfDay(), hoje.plusDays(1).atStartOfDay()));
    }

    // ---------- Histórico ----------

    public List<Sessao> filtrarHistorico(PeriodoHistorico periodo, String texto) {
        LocalDate inicio = periodo.inicio(LocalDate.now());
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> {
            List<SessaoDAO.Linha> linhas = sessaoDAO.historico(c, inicio.atStartOfDay(), texto);
            // carrega só os clientes que aparecem no resultado (não a lista inteira a cada tecla)
            Map<Integer, Cliente> clientes = new HashMap<>();
            for (Cliente cl : clienteDAO.porIds(c, linhas.stream().map(l -> l.idCliente).collect(Collectors.toSet()), hoje)) {
                clientes.put(cl.getIdCliente(), cl);
            }
            List<Sessao> lista = new ArrayList<>();
            for (SessaoDAO.Linha l : linhas) {
                lista.add(montar(c, clientes, l, 0));
            }
            return lista;
        });
    }

    // ---------- Reservas ----------

    public Reserva registrarReserva(Cliente cliente, Dispositivo dispositivo, LocalDateTime dataHora) {
        return registrarReserva(cliente, dispositivo, dataHora, Regras.DURACAO_RESERVA_MINUTOS, null, false);
    }

    /** Valor previsto de uma reserva (valor/hora do tipo x duração). */
    public static BigDecimal valorReserva(Dispositivo d, int minutos) {
        return d.getValorHora().multiply(BigDecimal.valueOf(minutos))
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    }

    /** Entrada mínima de uma reserva (percentual configurado, padrão 50%). */
    public static BigDecimal entradaReserva(Dispositivo d, int minutos) {
        return valorReserva(d, minutos).multiply(Regras.PERCENTUAL_ENTRADA).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /**
     * Registra a reserva (sempre tempo FECHADO).
     * @param minutos            duração (30 min a 8 h)
     * @param formaEntrada       forma em que o cliente pagou a entrada agora; null = ainda não pagou
     * @param ignorarAviso       true quando o atendente já confirmou o aviso de sessão sem hora para acabar
     * @throws AvisoReserva      se o equipamento está em uso sem hora para acabar (pode confirmar e repetir)
     */
    public Reserva registrarReserva(Cliente cliente, Dispositivo dispositivo, LocalDateTime dataHora, int minutos,
                                    String formaEntrada, boolean ignorarAviso) {
        LocalDateTime agora = LocalDateTime.now();
        if (dataHora.isBefore(agora)) {
            throw new IllegalArgumentException("A reserva precisa ser para um horário futuro.");
        }
        if (minutos < 30 || minutos > 8 * 60) {
            throw new IllegalArgumentException("A reserva deve durar de 30 minutos a 8 horas.");
        }
        LocalDateTime fim = dataHora.plusMinutes(minutos);
        BigDecimal valor = valorReserva(dispositivo, minutos);
        BigDecimal entrada = entradaReserva(dispositivo, minutos);
        Integer idFuncionario = formaEntrada == null ? null : Contexto.idFuncionario();
        int id = Transacao.executar(c -> {
            travarUtilizavel(c, dispositivo.getIdEquipamento());
            verificarConflito(c, dispositivo, 0, dataHora, fim, agora, ignorarAviso);
            int r = reservaDAO.inserir(c, dataHora, fim, valor, Regras.PERCENTUAL_ENTRADA, entrada,
                    cliente.getIdCliente(), dispositivo.getIdEquipamento());
            if (formaEntrada != null && entrada.signum() > 0) {
                pagamentoDAO.registrar(c, LocalDateTime.now(), entrada, "ENTRADA", PagamentoDAO.RESERVA,
                        idForma(c, formaEntrada), idFuncionario, null, r, null);
                reservaDAO.confirmarEntrada(c, r);
            }
            return r;
        });
        return new Reserva(id, cliente, dispositivo, dataHora, fim);
    }

    public void alterarReserva(Reserva reserva, LocalDateTime novaDataHora) {
        alterarReserva(reserva, novaDataHora, false);
    }

    /** Muda o horário mantendo a duração. @throws AvisoReserva como em registrarReserva */
    public void alterarReserva(Reserva reserva, LocalDateTime novaDataHora, boolean ignorarAviso) {
        LocalDateTime agora = LocalDateTime.now();
        if (novaDataHora.isBefore(agora)) {
            throw new IllegalArgumentException("A reserva precisa ser para um horário futuro.");
        }
        Transacao.executar(c -> {
            travarUtilizavel(c, reserva.getDispositivo().getIdEquipamento());
            ReservaDAO.Linha atual = reservaDAO.travar(c, reserva.getIdReserva());
            long duracao = ChronoUnit.MINUTES.between(atual.inicio, atual.fim);
            LocalDateTime novoFim = novaDataHora.plusMinutes(duracao);
            verificarConflito(c, reserva.getDispositivo(), reserva.getIdReserva(), novaDataHora, novoFim, agora, ignorarAviso);
            reservaDAO.alterarHorario(c, reserva.getIdReserva(), novaDataHora, novoFim);
            return null;
        });
    }

    /** Cancelar = status 'CANCELADA' (a reserva não é apagada, fica no histórico). */
    public void cancelarReserva(Reserva reserva) {
        Transacao.executar(c -> {
            if (reservaDAO.cancelar(c, reserva.getIdReserva()) != 1) {
                throw new IllegalStateException("Essa reserva não está mais ativa (já foi usada, cancelada ou marcada).");
            }
            return null;
        });
    }

    private void verificarConflito(Connection c, Dispositivo d, int idIgnorar, LocalDateTime ini, LocalDateTime fim,
                                   LocalDateTime agora, boolean ignorarAviso) throws SQLException {
        if (reservaDAO.conflitos(c, d.getIdEquipamento(), idIgnorar, ini, fim, Regras.JANELA_MINUTOS) > 0) {
            throw new IllegalStateException("Esse dispositivo já tem reserva em um horário próximo (mínimo de "
                    + Regras.JANELA_MINUTOS + " minutos de intervalo).");
        }
        Optional<LocalDateTime> fechadaAte = reservaDAO.sessaoFechadaAte(c, d.getIdEquipamento());
        if (fechadaAte.isPresent() && ini.isBefore(fechadaAte.get().plusMinutes(Regras.JANELA_MINUTOS))) {
            List<String> livres = equipamentoDAO.livresMesmoTipo(c, d.getIdEquipamento(), ini, fim, agora, Regras.JANELA_MINUTOS);
            throw new IllegalStateException("O dispositivo " + d.getNome() + " está em uso até "
                    + fechadaAte.get().toLocalTime() + "." + sugestao(livres));
        }
        if (!ignorarAviso && ini.isBefore(agora.plusMinutes(Regras.JANELA_MINUTOS))
                && reservaDAO.sessaoAbertaEmAndamento(c, d.getIdEquipamento())) {
            List<String> livres = equipamentoDAO.livresMesmoTipo(c, d.getIdEquipamento(), ini, fim, agora, Regras.JANELA_MINUTOS);
            throw new AvisoReserva("O dispositivo " + d.getNome() + " está em uso sem hora para acabar." + sugestao(livres));
        }
    }

    public List<Reserva> getReservasDoDia(LocalDate dia) {
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> {
            Map<Integer, Cliente> clientes = clientesPorId(c, hoje);
            List<Reserva> lista = new ArrayList<>();
            for (ReservaDAO.Linha l : reservaDAO.ativasNoPeriodo(c, dia.atStartOfDay(), dia.plusDays(1).atStartOfDay())) {
                Dispositivo d = dispositivo(l.idEquipamento);
                Cliente cl = cliente(c, clientes, l.idCliente, hoje);
                if (d != null && cl != null) {
                    lista.add(new Reserva(l.idReserva, cl, d, l.inicio, l.fim));
                }
            }
            return lista;
        });
    }

    public Set<LocalDate> getDiasComReserva(YearMonth mes) {
        // inclui a semana anterior e a seguinte, que também aparecem no calendário
        LocalDate ini = mes.atDay(1).minusDays(7);
        LocalDate fim = mes.atEndOfMonth().plusDays(15);
        return Transacao.consultar(c -> reservaDAO.diasComReserva(c, ini, fim));
    }

    public List<Dispositivo> getDispositivos() {
        return dispositivos;
    }

    public List<Cliente> getClientes() {
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> clienteDAO.listarAtivos(c, hoje));
    }

    /** Saldo de crédito de tempo do cliente, em minutos (créditos dentro da validade). */
    public int getSaldoCredito(Cliente cliente) {
        LocalDate hoje = LocalDate.now();
        return Transacao.consultar(c -> creditoDAO.saldo(c, cliente.getIdCliente(), hoje));
    }

    // ---------- auxiliares ----------

    private Map<Integer, Cliente> clientesPorId(Connection c, LocalDate hoje) throws SQLException {
        Map<Integer, Cliente> m = new HashMap<>();
        for (Cliente cl : clienteDAO.listarAtivos(c, hoje)) {
            m.put(cl.getIdCliente(), cl);
        }
        return m;
    }

    /**
     * Cliente do mapa de ativos; se não estiver lá (cliente desativado ou anonimizado), busca pelo id.
     * Guarda no mapa para não repetir a consulta. null = o id não existe no banco.
     */
    private Cliente cliente(Connection c, Map<Integer, Cliente> clientes, int idCliente, LocalDate hoje) throws SQLException {
        Cliente cl = clientes.get(idCliente);
        if (cl == null) {
            cl = clienteDAO.porId(c, idCliente, hoje).orElse(null);
            if (cl != null) {
                clientes.put(idCliente, cl);
            }
        }
        return cl;
    }

    /**
     * Equipamento pelo id (inclusive em manutenção). null = cadastrado em outro computador depois que
     * a lista foi lida: o Timer relê a lista (recarregarDispositivosSePreciso).
     */
    private Dispositivo dispositivo(int idEquipamento) {
        Dispositivo d = dispositivoPorId.get(idEquipamento);
        if (d == null) {
            faltouDispositivo = true;
        }
        return d;
    }

    private volatile boolean faltouDispositivo;

    /** Relê os equipamentos se alguma consulta encontrou um id desconhecido (cadastro feito em outro PC). */
    public void recarregarDispositivosSePreciso() {
        if (faltouDispositivo) {
            faltouDispositivo = false;
            recarregarDispositivos();
        }
    }

    private Sessao montar(Connection c, Map<Integer, Cliente> clientes, SessaoDAO.Linha l, int gratisDisponivel)
            throws SQLException {
        Cliente cliente = cliente(c, clientes, l.idCliente, LocalDate.now());
        if (cliente == null) {
            // não deveria acontecer (há FK): mostra claramente em vez de inventar dados
            LOG.warning(() -> "Sessão " + l.idSessao + " com cliente inexistente: " + l.idCliente);
            cliente = new Cliente(l.idCliente, "(cadastro não encontrado)", null, "", "", "");
        }
        Dispositivo d = dispositivo(l.idEquipamento);
        if (d == null) {
            LOG.warning(() -> "Sessão " + l.idSessao + " com equipamento inexistente: " + l.idEquipamento);
            d = new Dispositivo(l.idEquipamento, "(equipamento não encontrado)",
                    new TipoEquipamento(l.idTipo, "?", l.valorHora, TipoDispositivo.PC));
        }
        return new Sessao(l.idSessao, cliente, d, l.inicio, l.previsto, l.fim, TipoTempo.valueOf(l.tipoTempo),
                l.valorHora, gratisDisponivel, l.valorTotal, l.entradaPaga);
    }

    private static int idNumerico(String id, String prefixo) {
        String s = id == null ? "" : id.trim().toUpperCase(Locale.ROOT);
        if (s.startsWith(prefixo)) {
            s = s.substring(prefixo.length());
        }
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new ErroBanco("Identificador inválido: " + id);
        }
    }
}
