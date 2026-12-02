package geeks.view;

import geeks.model.LojaModel;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loja (só gerente): preços (valor da hora de cada tipo e mensalidade do Clube) e equipamentos
 * (cadastrar, colocar em manutenção, voltar a usar).
 */
public class PainelLoja extends PainelPagina {
    private final Map<String, CampoGeeks> camposPreco = new LinkedHashMap<>();
    private final JPanel listaPrecos = Componentes.transparente(new GridLayout(0, 2, 12, 10));
    private final BotaoGeeks btSalvarPrecos = new BotaoGeeks("Salvar preços", Icone.Tipo.CHECK, BotaoGeeks.Estilo.PREENCHIDO);
    private final CampoGeeks campoEquip = new CampoGeeks("Nome (ex.: PC05)");
    private final JPanel areaTipos = Componentes.transparente(new BorderLayout());
    private SeletorOpcoes tipos;
    private final BotaoGeeks btAdicionar = new BotaoGeeks("Adicionar", Icone.Tipo.MAIS, BotaoGeeks.Estilo.ESCURO);
    private final JPanel listaEquip = Componentes.transparente(new GridLayout(0, 1, 0, 8));
    private ActionListener listenerManutencao;

    public PainelLoja() {
        super("Loja");
        JPanel corpo = Componentes.transparente(new GridLayout(1, 2, 26, 0));

        CartaoGeeks precos = new CartaoGeeks();
        precos.setLayout(new BorderLayout(0, 14));
        precos.setBorder(new EmptyBorder(20, 22, 20, 22));
        precos.add(Componentes.rotuloIcone("Preços", Icone.Tipo.MOEDA, Tema.BRANCO, 22), BorderLayout.NORTH);
        JPanel meioPrecos = Componentes.transparente(new BorderLayout(0, 12));
        meioPrecos.add(listaPrecos, BorderLayout.NORTH);
        meioPrecos.add(Componentes.rotulo("<html>O novo preço vale para as sessões que começarem depois de salvar; "
                + "as que já estão abertas continuam com o preço de quando começaram.</html>", Font.PLAIN, 13, Tema.CINZA),
                BorderLayout.CENTER);
        precos.add(meioPrecos, BorderLayout.CENTER);
        JPanel rodape = Componentes.transparente(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        rodape.add(btSalvarPrecos);
        precos.add(rodape, BorderLayout.SOUTH);

        CartaoGeeks equip = new CartaoGeeks();
        equip.setLayout(new BorderLayout(0, 14));
        equip.setBorder(new EmptyBorder(20, 22, 20, 22));
        JPanel novo = Componentes.transparente(new BorderLayout(0, 10));
        novo.add(Componentes.rotuloIcone("Equipamentos", Icone.Tipo.CONTROLE, Tema.BRANCO, 22), BorderLayout.NORTH);
        JPanel linha = Componentes.transparente(new BorderLayout(10, 0));
        linha.add(campoEquip, BorderLayout.CENTER);
        linha.add(btAdicionar, BorderLayout.EAST);
        JPanel cadastro = Componentes.transparente(new BorderLayout(0, 8));
        cadastro.add(linha, BorderLayout.NORTH);
        cadastro.add(areaTipos, BorderLayout.CENTER);
        novo.add(cadastro, BorderLayout.CENTER);
        equip.add(novo, BorderLayout.NORTH);
        JPanel envolveLista = Componentes.transparente(new BorderLayout());
        envolveLista.add(listaEquip, BorderLayout.NORTH);
        javax.swing.JScrollPane rolaEquip = rolagem(envolveLista);
        // altura fixa: com muitos equipamentos a lista rola aqui dentro (não empurra o histórico para baixo)
        rolaEquip.setPreferredSize(new java.awt.Dimension(300, 240));
        equip.add(rolaEquip, BorderLayout.CENTER);
        campoEquip.addActionListener(e -> btAdicionar.doClick());

        corpo.add(precos);
        corpo.add(equip);

        // embaixo: histórico dos preços (gráfico + registro das mudanças); em tela baixa a página rola
        Preenche pagina = new Preenche();
        pagina.setLayout(new BorderLayout(0, 20));
        pagina.add(corpo, BorderLayout.NORTH);
        pagina.add(criarHistorico(), BorderLayout.CENTER);
        getCorpo().add(rolagem(pagina), BorderLayout.CENTER);
    }

    // ------------------------------------------------------------------ histórico de preços

    private final GraficoLinhas graficoPrecos = new GraficoLinhas();
    private final JPanel listaMudancas = Componentes.transparente(new GridLayout(0, 1, 0, 8));
    private final javax.swing.JLabel lbPeriodoPreco = Componentes.rotulo(" ", Font.BOLD, 18, Tema.BRANCO);
    private final SeletorOpcoes escolhaPreco = new SeletorOpcoes(List.of("Preço por hora", "Mensalidade do Clube"), 0);
    private final SeletorOpcoes escolhaPeriodo = new SeletorOpcoes(List.of("Mês", "Ano"), 1);
    private final BotaoGeeks btPrecoAnterior = new BotaoGeeks("<", null, BotaoGeeks.Estilo.CONTORNO);
    private final BotaoGeeks btPrecoProximo = new BotaoGeeks(">", null, BotaoGeeks.Estilo.CONTORNO);
    private final BotaoGeeks btPrecoHoje = new BotaoGeeks("Hoje", null, BotaoGeeks.Estilo.LINK);

    private JComponent criarHistorico() {
        CartaoGeeks c = new CartaoGeeks();
        c.setLayout(new BorderLayout(0, 12));
        c.setBorder(new EmptyBorder(18, 22, 16, 22));

        lbPeriodoPreco.setIcon(new Icone(Icone.Tipo.CALENDARIO, 20, Tema.AMARELO));
        lbPeriodoPreco.setIconTextGap(10);
        JPanel titulo = Componentes.transparente(new FlowLayout(FlowLayout.LEFT, 16, 0));
        titulo.add(Componentes.rotuloIcone("Histórico de preços", Icone.Tipo.MOEDA, Tema.BRANCO, 22));
        titulo.add(lbPeriodoPreco);
        JPanel navegacao = Componentes.transparente(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        navegacao.add(escolhaPeriodo);
        navegacao.add(btPrecoHoje);
        navegacao.add(btPrecoAnterior);
        navegacao.add(btPrecoProximo);
        JPanel cabecalho = Componentes.transparente(new BorderLayout(0, 10));
        JPanel linha1 = Componentes.transparente(new BorderLayout());
        linha1.add(titulo, BorderLayout.WEST);
        linha1.add(navegacao, BorderLayout.EAST);
        cabecalho.add(linha1, BorderLayout.NORTH);
        cabecalho.add(escolhaPreco, BorderLayout.SOUTH);
        c.add(cabecalho, BorderLayout.NORTH);

        graficoPrecos.setDegrau(true);
        graficoPrecos.setMensagemVazio("Sem preços registrados neste período.");
        graficoPrecos.setPreferredSize(new java.awt.Dimension(600, 300));

        JPanel registro = Componentes.transparente(new BorderLayout(0, 8));
        registro.add(Componentes.rotuloIcone("Registro de mudanças", Icone.Tipo.LISTA, Tema.AMARELO, 15), BorderLayout.NORTH);
        JPanel envolve = Componentes.transparente(new BorderLayout());
        envolve.add(listaMudancas, BorderLayout.NORTH);
        registro.add(rolagem(envolve), BorderLayout.CENTER);
        registro.setPreferredSize(new java.awt.Dimension(380, 300));

        JPanel meio = Componentes.transparente(new BorderLayout(22, 0));
        meio.add(graficoPrecos, BorderLayout.CENTER);
        meio.add(registro, BorderLayout.EAST);
        c.add(meio, BorderLayout.CENTER);
        c.setMinimumSize(new java.awt.Dimension(400, 340));
        c.setPreferredSize(new java.awt.Dimension(800, 360));
        return c;
    }

    /**
     * Mostra o histórico.
     * @param podeAvancar  false quando o próximo período está no futuro
     * @param periodoAtual true quando o período mostrado contém hoje
     */
    public void atualizarHistorico(LojaModel.HistoricoPrecos h, boolean podeAvancar, boolean periodoAtual) {
        lbPeriodoPreco.setText(h.titulo());
        btPrecoProximo.setEnabled(podeAvancar);
        btPrecoHoje.setEnabled(!periodoAtual);
        graficoPrecos.definir(h.grafico());
        listaMudancas.removeAll();
        if (h.mudancas().isEmpty()) {
            listaMudancas.add(Componentes.rotulo("Nenhuma mudança de preço neste período.", Font.PLAIN, 13, Tema.CINZA));
        }
        for (LojaModel.MudancaPreco m : h.mudancas()) {
            listaMudancas.add(linhaMudanca(m));
        }
        listaMudancas.revalidate();
        listaMudancas.repaint();
    }

    private JComponent linhaMudanca(LojaModel.MudancaPreco m) {
        CartaoGeeks c = new CartaoGeeks();
        c.setLayout(new BorderLayout(0, 2));
        c.setBorder(new EmptyBorder(8, 12, 8, 12));
        String valores = m.de() == null ? "começou em " + Formatador.moeda(m.para())
                : Formatador.moeda(m.de()) + "  ->  " + Formatador.moeda(m.para());
        Color corValor = m.de() == null ? Tema.BRANCO : m.para().compareTo(m.de()) > 0 ? new Color(0x3DDC84) : Tema.VERMELHO;
        JPanel topo = Componentes.transparente(new BorderLayout(8, 0));
        topo.add(Componentes.rotulo(m.item(), Font.BOLD, 14, Tema.BRANCO), BorderLayout.WEST);
        topo.add(Componentes.rotulo(valores, Font.BOLD, 14, corValor), BorderLayout.EAST);
        c.add(topo, BorderLayout.NORTH);
        c.add(Componentes.rotulo(geeks.model.Textos.data(m.quando().toLocalDate()) + " às "
                + String.format("%02d:%02d", m.quando().getHour(), m.quando().getMinute()) + "  ·  " + m.quem(),
                Font.PLAIN, 12, Tema.CINZA), BorderLayout.SOUTH);
        return c;
    }

    /** 0 = Mês, 1 = Ano. */
    public geeks.model.PeriodoPreco getPeriodoPreco() {
        return escolhaPeriodo.getIndice() == 1 ? geeks.model.PeriodoPreco.ANO : geeks.model.PeriodoPreco.MES;
    }

    /** true = mensalidade do Clube; false = preço por hora. */
    public boolean isHistoricoMensalidade() {
        return escolhaPreco.getIndice() == 1;
    }

    /** Trocar o tipo de preço ou o período (Mês/Ano). */
    public void addListenerHistorico(Runnable r) {
        escolhaPreco.addListenerSelecao(r);
        escolhaPeriodo.addListenerSelecao(r);
    }

    public void addListenerPrecoAnterior(ActionListener l) {
        btPrecoAnterior.addActionListener(l);
    }

    public void addListenerPrecoProximo(ActionListener l) {
        btPrecoProximo.addActionListener(l);
    }

    public void addListenerPrecoHoje(ActionListener l) {
        btPrecoHoje.addActionListener(l);
    }

    @Override
    public void animarEntrada() {
        super.animarEntrada();
        graficoPrecos.reanimar();
    }

    /** Conteúdo da página que ocupa a altura toda quando cabe e rola quando a tela é baixa. */
    private static final class Preenche extends JPanel implements javax.swing.Scrollable {
        Preenche() {
            setOpaque(false);
        }

        @Override
        public java.awt.Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) {
            return 18;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) {
            return Math.max(18, r.height - 40);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof javax.swing.JViewport v && v.getHeight() >= getPreferredSize().height;
        }
    }

    public void atualizarPrecos(Map<String, BigDecimal> precos) {
        listaPrecos.removeAll();
        camposPreco.clear();
        for (Map.Entry<String, BigDecimal> e : precos.entrySet()) {
            boolean clube = e.getKey().toLowerCase().contains("clube");
            listaPrecos.add(Componentes.rotuloIcone(clube ? e.getKey() + " (por mês)" : e.getKey() + " (por hora)",
                    clube ? Icone.Tipo.COROA : Icone.Tipo.RELOGIO, Tema.BRANCO, 15));
            CampoGeeks campo = new CampoGeeks("0,00");
            campo.setText(e.getValue().toPlainString().replace('.', ','));
            camposPreco.put(e.getKey(), campo);
            listaPrecos.add(campo);
        }
        listaPrecos.revalidate();
        listaPrecos.repaint();
    }

    public void atualizarEquipamentos(List<LojaModel.Equipamento> lista, List<String> nomesTipos) {
        if (tipos == null && !nomesTipos.isEmpty()) {
            tipos = new SeletorOpcoes(nomesTipos, 0);
            areaTipos.add(tipos, BorderLayout.WEST);
        }
        listaEquip.removeAll();
        if (lista.isEmpty()) {
            listaEquip.add(Componentes.rotulo("Nenhum equipamento cadastrado.", Font.PLAIN, 16, Tema.CINZA));
        }
        for (LojaModel.Equipamento e : lista) {
            listaEquip.add(linhaEquipamento(e));
        }
        listaEquip.revalidate();
        listaEquip.repaint();
    }

    private JComponent linhaEquipamento(LojaModel.Equipamento e) {
        CartaoGeeks c = new CartaoGeeks();
        c.setLayout(new BorderLayout(12, 0));
        c.setBorder(new EmptyBorder(8, 14, 8, 10));
        JPanel textos = Componentes.transparente(new FlowLayout(FlowLayout.LEFT, 10, 4));
        textos.add(Componentes.rotulo(e.nome(), Font.BOLD, 16, e.emManutencao() ? Tema.CINZA : Tema.BRANCO));
        textos.add(new Componentes.Chip(e.tipo(), Tema.AZUL, Icone.Tipo.CONTROLE));
        textos.add(new Componentes.Chip(e.emManutencao() ? "Em manutenção" : e.emUso() ? "Em uso" : "Disponível",
                e.emManutencao() ? Tema.VERMELHO : e.emUso() ? Tema.AMARELO : Tema.CINZA,
                e.emManutencao() ? Icone.Tipo.ALERTA : Icone.Tipo.CHECK));
        c.add(textos, BorderLayout.CENTER);
        BotaoGeeks acao = new BotaoGeeks(e.emManutencao() ? "Voltar a usar" : "Manutenção", null,
                e.emManutencao() ? BotaoGeeks.Estilo.ESCURO : BotaoGeeks.Estilo.CONTORNO);
        acao.setActionCommand(e.id() + ":" + (e.emManutencao() ? "voltar" : "manutencao") + ":" + e.nome());
        acao.setEnabled(!e.emUso());
        if (e.emUso()) {
            acao.setToolTipText("Em uso agora: encerre a sessão antes.");
        }
        if (listenerManutencao != null) {
            acao.addActionListener(listenerManutencao);
        }
        c.add(acao, BorderLayout.EAST);
        return c;
    }

    /** Preços digitados (texto, como "10,50"), na mesma ordem da tela. */
    public Map<String, String> getPrecosDigitados() {
        Map<String, String> m = new LinkedHashMap<>();
        camposPreco.forEach((k, v) -> m.put(k, v.getText()));
        return m;
    }

    public String getNomeEquipamento() {
        return campoEquip.getText();
    }

    public String getTipoEquipamento() {
        return tipos == null ? null : tipos.getSelecionada();
    }

    public void limparNovoEquipamento() {
        campoEquip.setText("");
    }

    public void addListenerSalvarPrecos(ActionListener l) {
        btSalvarPrecos.addActionListener(l);
    }

    public void addListenerAdicionar(ActionListener l) {
        btAdicionar.addActionListener(l);
    }

    /** O actionCommand é "id:manutencao:nome" ou "id:voltar:nome". */
    public void addListenerManutencao(ActionListener l) {
        this.listenerManutencao = l;
    }
}
