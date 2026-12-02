package geeks.model;

import geeks.dados.ClienteDAO;
import geeks.dados.CreditoDAO;
import geeks.dados.Transacao;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Cadastro, correção, busca e ficha dos clientes (regras de nome, nascimento, CPF e responsável). */
public class ClienteService {
    private final ClienteDAO clienteDAO = new ClienteDAO();
    private final CreditoDAO creditoDAO = new CreditoDAO();

    /**
     * Cadastra o cliente com a data de nascimento e, se houver, o responsável (nome, CPF, telefone,
     * parentesco). Menor de 18 anos exige responsável com nome e CPF válido.
     */
    public Cliente cadastrar(String nome, String nascimentoTxt, String telefone, String cpf,
                             String respNome, String respCpf, String respTelefone, String respParentesco) {
        return cadastrar(nome, nascimentoTxt, telefone, cpf, false, respNome, respCpf, false, respTelefone, respParentesco);
    }

    /**
     * @param semCpf     o cliente não informou CPF (marcado na tela): fica sem CPF no cadastro
     * @param respSemCpf o responsável não informou CPF (marcado na tela): só o nome é obrigatório
     */
    public Cliente cadastrar(String nome, String nascimentoTxt, String telefone, String cpf, boolean semCpf,
                             String respNome, String respCpf, boolean respSemCpf, String respTelefone, String respParentesco) {
        DadosCliente d = validar(nome, nascimentoTxt, telefone, cpf, semCpf, respNome, respCpf, respSemCpf,
                respTelefone, respParentesco);
        LocalDate hoje = Relogio.hoje();
        return Transacao.executar(c -> {
            if (d.cpf() != null && clienteDAO.existeCpf(c, d.cpf())) {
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
    public Cliente atualizar(int idCliente, String nome, String nascimentoTxt, String telefone,
                             String respNome, String respCpf, String respTelefone, String respParentesco) {
        return atualizar(idCliente, nome, nascimentoTxt, telefone, respNome, respCpf, false, respTelefone, respParentesco);
    }

    /**
     * @param respSemCpf o responsável não tem CPF informado (marcado na tela). Quem foi cadastrado
     *                   sem CPF continua sem (o CPF do cliente não muda na edição).
     */
    public Cliente atualizar(int idCliente, String nome, String nascimentoTxt, String telefone,
                             String respNome, String respCpf, boolean respSemCpf, String respTelefone, String respParentesco) {
        LocalDate hoje = Relogio.hoje();
        Cliente atual = Transacao.consultar(c -> clienteDAO.porId(c, idCliente, hoje).orElse(null));
        if (atual == null) {
            throw new IllegalArgumentException("Cliente não encontrado.");
        }
        boolean semCpf = atual.getCpf() == null || atual.getCpf().isBlank();
        DadosCliente d = validar(nome, nascimentoTxt, telefone, atual.getCpf(), semCpf, respNome, respCpf, respSemCpf,
                respTelefone, respParentesco);
        return Transacao.executar(c -> {
            clienteDAO.atualizar(c, idCliente, d.nome(), d.nascimento(), d.tel());
            if (d.temResponsavel()) {
                clienteDAO.salvarResponsavel(c, idCliente, d.rNome(), d.rCpf(), d.rTel(), d.rPar());
            }
            return clienteDAO.porId(c, idCliente, hoje).orElseThrow();
        });
    }

    /** Dados do cliente já conferidos (mesmas regras para cadastrar e editar). */
    record DadosCliente(String nome, LocalDate nascimento, String tel, String cpf, boolean temResponsavel,
                        String rNome, String rCpf, String rTel, String rPar) {
    }

    /** Versão com CPF obrigatório (cliente e responsável). */
    static DadosCliente validar(String nome, String nascimentoTxt, String telefone, String cpf,
                                String respNome, String respCpf, String respTelefone, String respParentesco) {
        return validar(nome, nascimentoTxt, telefone, cpf, false, respNome, respCpf, false, respTelefone, respParentesco);
    }

    /**
     * Confere os campos digitados (sem banco). cpf e rCpf do resultado ficam null quando não informados.
     * @param semCpf     cliente sem CPF ("Sem CPF" marcado): o que estiver no campo é ignorado
     * @param respSemCpf responsável sem CPF: basta o nome
     * @throws IllegalArgumentException com a mensagem para a tela
     */
    static DadosCliente validar(String nome, String nascimentoTxt, String telefone, String cpf, boolean semCpf,
                                String respNome, String respCpf, boolean respSemCpf, String respTelefone,
                                String respParentesco) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("Informe o nome do cliente.");
        }
        if (nome.trim().length() > 100) {
            throw new IllegalArgumentException("O nome pode ter no máximo 100 caracteres.");
        }
        LocalDate hoje = Relogio.hoje();
        LocalDate nascimento = lerData(nascimentoTxt);
        if (nascimento == null || nascimento.isAfter(hoje) || nascimento.isBefore(hoje.minusYears(120))) {
            throw new IllegalArgumentException("Informe a data de nascimento no formato dd/mm/aaaa (ex.: 15/03/2010).");
        }
        String cpfNumeros = Cpf.numeros(cpf);
        if (semCpf) {
            cpfNumeros = null;
        } else if (!Cpf.valido(cpfNumeros)) {
            throw new IllegalArgumentException("CPF inválido. Se o cliente não quiser informar, marque \"Sem CPF\".");
        }
        String tel = telefone == null ? "" : telefone.trim();
        int digitosTel = tel.replaceAll("\\D", "").length();
        if (tel.length() > 20 || (digitosTel > 0 && digitosTel < 10)) {
            throw new IllegalArgumentException("Telefone inválido: informe o DDD e o número (10 ou 11 dígitos).");
        }
        boolean menor = nascimento.plusYears(18).isAfter(hoje);
        String rNome = respNome == null ? "" : respNome.trim();
        String rCpf = respSemCpf ? "" : Cpf.numeros(respCpf);
        String rTel = respTelefone == null ? "" : respTelefone.trim();
        String rPar = respParentesco == null ? "" : respParentesco.trim();
        boolean temResponsavel = !rNome.isEmpty() || !rCpf.isEmpty();
        if (menor && !temResponsavel) {
            throw new IllegalArgumentException("Clientes menores de 18 anos precisam de um responsável (nome"
                    + (respSemCpf ? "" : " e CPF") + ").");
        }
        if (temResponsavel) {
            if (rNome.isEmpty() || rNome.length() > 100) {
                throw new IllegalArgumentException("Informe o nome do responsável (até 100 caracteres).");
            }
            if (!respSemCpf && !Cpf.valido(rCpf)) {
                throw new IllegalArgumentException("CPF do responsável inválido. Se ele não quiser informar, marque \"Sem CPF\".");
            }
            if (!rCpf.isEmpty() && rCpf.equals(cpfNumeros)) {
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
        return new DadosCliente(nome.trim(), nascimento, tel, cpfNumeros, temResponsavel, rNome,
                rCpf.isEmpty() ? null : rCpf, rTel, rPar);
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

    /** Ficha completa do cliente (janela "Dados do usuário"); null se não existir. */
    public FichaCliente ficha(int idCliente) {
        LocalDate hoje = Relogio.hoje();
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
    public List<Cliente> buscarVarios(String termo) {
        if (termo == null || termo.isBlank()) {
            return List.of();
        }
        String numeros = Cpf.numeros(termo);
        LocalDate hoje = Relogio.hoje();
        return Transacao.consultar(c -> numeros.length() == 11
                ? clienteDAO.porCpf(c, numeros, hoje).map(List::of).orElse(List.of())
                : clienteDAO.listarPorParteDoNome(c, termo.trim(), hoje));
    }

    /** Busca por CPF (somente números) ou por parte do nome. */
    public Cliente buscar(String termo) {
        if (termo == null || termo.isBlank()) {
            return null;
        }
        String numeros = Cpf.numeros(termo);
        LocalDate hoje = Relogio.hoje();
        return Transacao.consultar(c -> {
            Optional<Cliente> r = numeros.length() == 11
                    ? clienteDAO.porCpf(c, numeros, hoje)
                    : clienteDAO.porParteDoNome(c, termo.trim(), hoje);
            return r.orElse(null);
        });
    }

    /** O que a anonimização vai fazer (para a tela mostrar antes de confirmar). */
    public record PreviaRemocao(String nome, long reservasAtivas, boolean clubeAtivo, int minutosCredito) {
    }

    /** Prévia para a confirmação. Só o gerente. */
    public PreviaRemocao previaRemocao(int idCliente) {
        Contexto.exigirGerente();
        LocalDate hoje = Relogio.hoje();
        return Transacao.consultar(c -> {
            Cliente cl = clienteDAO.porId(c, idCliente, hoje)
                    .orElseThrow(() -> new RegraNegocioException("Cliente não encontrado."));
            return new PreviaRemocao(cl.getNome(), clienteDAO.reservasAtivas(c, idCliente),
                    new geeks.dados.AssinaturaDAO().emDia(c, idCliente, hoje), creditoDAO.saldo(c, idCliente, hoje));
        });
    }

    /**
     * Apaga os dados pessoais do cliente (LGPD) sem apagar o histórico: o cadastro vira "Cliente
     * removido #id" sem CPF, telefone e responsável identificável; reservas ativas são canceladas,
     * o Clube é cancelado (sem estorno automático: se houver, é pelo Caixa) e o crédito de tempo é
     * zerado. Sessões, pagamentos e estornos continuam (o faturamento fecha igual).
     * Só o GERENTE. Tudo numa transação.
     *
     * @param confirmacao o nome do cliente digitado de novo pelo gerente (confirma que é a pessoa certa)
     * @throws RegraNegocioException se o cliente está jogando agora, já foi removido ou a confirmação não bate
     */
    public void anonimizar(int idCliente, String confirmacao) {
        Contexto.exigirGerente();
        LocalDate hoje = Relogio.hoje();
        LocalDateTime agora = Relogio.agora().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        geeks.dados.AssinaturaDAO assinaturas = new geeks.dados.AssinaturaDAO();
        Transacao.executar(c -> {
            Cliente cl = clienteDAO.porId(c, idCliente, hoje)
                    .orElseThrow(() -> new RegraNegocioException("Cliente não encontrado."));
            if (!clienteDAO.travarParaAnonimizar(c, idCliente)) {
                throw new RegraNegocioException("Os dados desse cliente já foram removidos.");
            }
            if (confirmacao == null || !normalizar(confirmacao).equals(normalizar(cl.getNome()))) {
                throw new RegraNegocioException("Para confirmar, digite o nome do cliente exatamente como está no cadastro.");
            }
            if (clienteDAO.emSessaoAberta(c, idCliente)) {
                throw new RegraNegocioException(cl.getNome() + " está em uma sessão agora. Encerre a sessão antes de remover os dados.");
            }
            clienteDAO.cancelarReservas(c, idCliente);
            assinaturas.cancelar(c, idCliente);
            clienteDAO.zerarCredito(c, idCliente);
            clienteDAO.anonimizar(c, idCliente, agora);
            return null;
        });
    }

    private static String normalizar(String s) {
        return s.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    /** Clientes ativos, por nome. */
    public List<Cliente> ativos() {
        LocalDate hoje = Relogio.hoje();
        return Transacao.consultar(c -> clienteDAO.listarAtivos(c, hoje));
    }
}
