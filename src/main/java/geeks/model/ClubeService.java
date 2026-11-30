package geeks.model;

import geeks.dados.AssinaturaDAO;
import geeks.dados.ClienteDAO;
import geeks.dados.EquipamentoDAO;
import geeks.dados.PagamentoDAO;
import geeks.dados.Transacao;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Clube Geeks: assinar, renovar, cancelar e quem está vencendo. */
public class ClubeService {
    private final AssinaturaDAO assinaturaDAO = new AssinaturaDAO();
    private final ClienteDAO clienteDAO = new ClienteDAO();
    private final EquipamentoDAO equipamentoDAO = new EquipamentoDAO();
    private final PagamentoDAO pagamentoDAO = new PagamentoDAO();

    /** Assinaturas ativas que vencem nos próximos {@code dias} ou venceram nos últimos {@code dias}. */
    public List<GeeksModel.ClubeVencendo> vencendo(int dias) {
        LocalDate hoje = Relogio.hoje();
        return Transacao.consultar(c -> {
            Map<Integer, Cliente> clientes = new HashMap<>();
            for (Cliente cl : clienteDAO.listarAtivos(c, hoje)) {
                clientes.put(cl.getIdCliente(), cl);
            }
            List<GeeksModel.ClubeVencendo> l = new ArrayList<>();
            for (AssinaturaDAO.Vencimento v : assinaturaDAO.vencendo(c, hoje.minusDays(dias), hoje.plusDays(dias))) {
                Cliente cl = clientes.get(v.idCliente());
                if (cl != null) {
                    l.add(new GeeksModel.ClubeVencendo(cl, v.fim()));
                }
            }
            return l;
        });
    }

    /** Último dia do Clube do cliente (null = não assina ou cancelou). */
    public LocalDate ate(Cliente cliente) {
        return Transacao.consultar(c -> assinaturaDAO.fimDaAtiva(c, cliente.getIdCliente()));
    }

    /**
     * Assinar (Plano.CLUBE) ou cancelar (Plano.NENHUM) o Clube Geeks.
     * Assinar: cria assinatura de 1 mês ou renova a ativa (o mês novo começa no fim do atual) e
     * registra o pagamento da mensalidade atual do banco. Cancelar: só o gerente.
     * @param formaPagamento forma da mensalidade (Dinheiro, PIX, Débito, Crédito)
     */
    public void assinar(Cliente cliente, Plano plano, String formaPagamento) {
        int idFuncionario = Contexto.idFuncionario();
        LocalDate hoje = Relogio.hoje();
        if (plano == Plano.NENHUM) {
            Contexto.exigirGerente(); // cancelar o Clube é decisão do gerente (o estorno, se houver, é pelo Caixa)
            Transacao.executar(c -> assinaturaDAO.cancelar(c, cliente.getIdCliente()));
            cliente.setPlano(Plano.NENHUM);
            return;
        }
        Transacao.executar(c -> {
            PlanoClube clube = equipamentoDAO.planoClube(c).orElseThrow(() -> new RegraNegocioException(
                    "O plano \"Clube Geeks\" não está cadastrado no banco. Avise o gerente."));
            if (!clienteDAO.travarAtivo(c, cliente.getIdCliente())) {
                throw new RegraNegocioException("O cadastro de " + cliente.getNome() + " não está mais ativo. Atualize a tela.");
            }
            Optional<Integer> ativa = assinaturaDAO.ativaParaAtualizar(c, cliente.getIdCliente());
            int idAssinatura;
            if (ativa.isPresent()) {
                idAssinatura = ativa.get();
                assinaturaDAO.renovar(c, idAssinatura, hoje);
            } else {
                idAssinatura = assinaturaDAO.criar(c, clube.idPlano(), cliente.getIdCliente(), hoje);
            }
            String forma = formaPagamento == null || formaPagamento.isBlank() ? Regras.FORMA_PAGAMENTO_PADRAO : formaPagamento;
            pagamentoDAO.registrar(c, Relogio.agora(), clube.mensalidade(), null, PagamentoDAO.ASSINATURA,
                    pagamentoDAO.idForma(c, forma), idFuncionario, null, null, idAssinatura);
            return null;
        });
        cliente.setPlano(Plano.CLUBE);
    }
}
