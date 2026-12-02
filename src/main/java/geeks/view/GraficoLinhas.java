package geeks.view;

import geeks.model.DadosGrafico;
import geeks.model.Textos;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Gráfico de linhas no estilo do sistema: grade discreta, uma cor por linha com legenda no topo,
 * as linhas "se desenham" da esquerda para a direita ao aparecer e, com o mouse, uma linha-guia
 * mostra num balão o valor de cada série naquele ponto.
 * Com {@link #setDegrau(boolean)} as linhas andam em degrau (bom para preços, que mudam de uma vez).
 */
public class GraficoLinhas extends JComponent {
    /** Cores das séries, na ordem (a primeira é o amarelo da marca). */
    public static final Color[] CORES = {Tema.AMARELO, new Color(0x5B9BFF), new Color(0x3DDC84), new Color(0xFF6B8B),
            new Color(0xB07CFF), new Color(0xFF9F43), new Color(0x2ED3D3)};

    private static final int ESQ = 74;
    private static final int DIR = 16;
    private static final int TOPO = 40;
    private static final int BASE = 34;

    private DadosGrafico dados;
    private String mensagemVazio = "Sem dados neste período.";
    private boolean degrau;
    private double progresso = 1;
    private int hover = -1;
    private Timer timer;

    public GraficoLinhas() {
        setOpaque(false);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int novo = indiceEm(e.getX());
                if (novo != hover) {
                    hover = novo;
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hover = -1;
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public void setMensagemVazio(String mensagem) {
        this.mensagemVazio = mensagem;
    }

    public void setDegrau(boolean degrau) {
        this.degrau = degrau;
    }

    public void definir(DadosGrafico dados) {
        this.dados = dados;
        this.hover = -1;
        reanimar();
    }

    /** As linhas se desenham de novo (ao abrir a tela ou trocar o período). */
    public void reanimar() {
        if (timer != null) {
            timer.stop();
        }
        progresso = 0;
        timer = Animacao.executar(900, 0, p -> {
            progresso = p;
            repaint();
        }, () -> {
            progresso = 1;
            repaint();
        });
    }

    private int pontos() {
        return dados == null ? 0 : dados.rotulos().size();
    }

    /** Posição X do ponto i (pontos espalhados de ponta a ponta; um ponto só fica no meio). */
    private double xDe(int i, int plotX, int plotW) {
        int n = pontos();
        return n <= 1 ? plotX + plotW / 2.0 : plotX + plotW * (double) i / (n - 1);
    }

    private int indiceEm(int x) {
        int n = pontos();
        int plotW = getWidth() - ESQ - DIR;
        if (n == 0 || plotW <= 0 || x < ESQ - 10 || x > ESQ + plotW + 10) {
            return -1;
        }
        if (n == 1) {
            return 0;
        }
        return (int) Math.max(0, Math.min(n - 1, Math.round((x - ESQ) * (n - 1) / (double) plotW)));
    }

    private static double passoBonito(double bruto) {
        double exp = Math.floor(Math.log10(bruto));
        double base = Math.pow(10, exp);
        double f = bruto / base;
        double bonito = f <= 1 ? 1 : f <= 2 ? 2 : f <= 2.5 ? 2.5 : f <= 5 ? 5 : 10;
        return bonito * base;
    }

    /** Texto de um valor no eixo (curto) ou no balão (completo). */
    private String texto(double v, boolean eixo) {
        DadosGrafico.Unidade u = dados == null ? DadosGrafico.Unidade.QUANTIDADE : dados.unidade();
        switch (u) {
            case MOEDA:
                return eixo && v == Math.rint(v) ? "R$ " + Textos.inteiro(Math.round(v)) : Textos.moeda(BigDecimal.valueOf(v));
            case HORAS:
                if (eixo) {
                    return Textos.decimal1(v) + "h";
                }
                long min = Math.round(v * 60);
                return min / 60 + "h" + String.format("%02d", min % 60) + "min";
            default:
                return Textos.decimal1(v);
        }
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        int w = getWidth(), h = getHeight();
        int plotX = ESQ, plotY = TOPO, plotW = w - ESQ - DIR, plotH = h - TOPO - BASE;
        int n = pontos();
        if (dados == null || n == 0 || plotW <= 0 || plotH <= 0 || dados.series().isEmpty() || dados.vazio()) {
            g.setFont(Tema.fonte(Font.PLAIN, 17));
            g.setColor(Tema.CINZA);
            FontMetrics fm = g.getFontMetrics();
            g.drawString(mensagemVazio, (w - fm.stringWidth(mensagemVazio)) / 2, h / 2);
            g.dispose();
            return;
        }

        double max = 0;
        for (DadosGrafico.Serie s : dados.series()) {
            for (Double v : s.valores()) {
                if (v != null) {
                    max = Math.max(max, v);
                }
            }
        }
        max = Math.max(max, dados.unidade() == DadosGrafico.Unidade.HORAS ? 1 : 4);
        double passo = passoBonito(max / 4.0);
        // contagens e reais: marcas inteiras; horas: de meia em meia hora no mínimo
        passo = Math.max(dados.unidade() == DadosGrafico.Unidade.HORAS ? 0.5 : 1, passo);
        int marcas = Math.max(2, (int) Math.ceil(max / passo));
        double topoValor = passo * marcas;

        desenharLegenda(g, plotX, w);

        // grade e eixo Y
        g.setFont(Tema.fonte(Font.PLAIN, 12));
        FontMetrics fmY = g.getFontMetrics();
        for (int i = 0; i <= marcas; i++) {
            int y = (int) Math.round(plotY + plotH - plotH * (double) i / marcas);
            g.setColor(i == 0 ? new Color(0x4A4A4A) : new Color(0x262626));
            g.drawLine(plotX, y, plotX + plotW, y);
            String t = texto(i * passo, true);
            g.setColor(Tema.CINZA);
            g.drawString(t, plotX - 12 - fmY.stringWidth(t), y + 4);
        }

        // eixo X (pula rótulos se estiverem apertados)
        int maiorRotulo = 0;
        for (String r : dados.rotulos()) {
            maiorRotulo = Math.max(maiorRotulo, fmY.stringWidth(r));
        }
        double espaco = n <= 1 ? plotW : plotW / (double) (n - 1);
        int pula = Math.max(1, (int) Math.ceil((maiorRotulo + 12) / espaco));
        for (int i = 0; i < n; i++) {
            if (i % pula != 0 && i != hover) {
                continue;
            }
            String r = dados.rotulos().get(i);
            g.setFont(Tema.fonte(i == hover ? Font.BOLD : Font.PLAIN, 12));
            g.setColor(i == hover ? Tema.BRANCO : Tema.CINZA);
            FontMetrics fm = g.getFontMetrics();
            float x = (float) (xDe(i, plotX, plotW) - fm.stringWidth(r) / 2.0);
            x = Math.max(2, Math.min(x, w - fm.stringWidth(r) - 2));
            g.drawString(r, x, plotY + plotH + 22);
        }

        // linha-guia do mouse
        if (hover >= 0) {
            int gx = (int) Math.round(xDe(hover, plotX, plotW));
            g.setColor(new Color(255, 255, 255, 40));
            g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{4f, 4f}, 0f));
            g.drawLine(gx, plotY, gx, plotY + plotH);
        }

        // linhas (reveladas da esquerda para a direita)
        Shape clipOriginal = g.getClip();
        g.clipRect(0, 0, (int) (plotX + (plotW + DIR) * Animacao.suave(progresso)) + 1, h);
        List<DadosGrafico.Serie> series = dados.series();
        for (int s = series.size() - 1; s >= 0; s--) { // a primeira série fica por cima
            desenharSerie(g, series.get(s).valores(), CORES[s % CORES.length], s == 0, topoValor, plotX, plotY, plotW, plotH);
        }
        g.setClip(clipOriginal);

        if (hover >= 0 && progresso > 0.9) {
            desenharBalao(g, hover, topoValor, plotX, plotY, plotW, plotH, w);
        }
        g.dispose();
    }

    private void desenharSerie(Graphics2D g, List<Double> valores, Color cor, boolean preencher, double topoValor,
                               int plotX, int plotY, int plotW, int plotH) {
        List<Path2D.Double> trechos = new ArrayList<>();
        Path2D.Double atual = null;
        double ultimoY = 0;
        for (int i = 0; i < valores.size(); i++) {
            Double v = valores.get(i);
            if (v == null) {
                atual = null; // período futuro ou sem preço ainda: a linha para
                continue;
            }
            double x = xDe(i, plotX, plotW);
            double y = plotY + plotH - plotH * (v / topoValor);
            if (atual == null) {
                atual = new Path2D.Double();
                atual.moveTo(x, y);
                trechos.add(atual);
            } else if (degrau) {
                atual.lineTo(x, ultimoY);
                atual.lineTo(x, y);
            } else {
                atual.lineTo(x, y);
            }
            ultimoY = y;
        }
        int base = plotY + plotH;
        for (Path2D.Double t : trechos) {
            if (preencher) {
                // área suave embaixo da primeira linha (destaca a principal)
                Path2D.Double area = new Path2D.Double(t);
                java.awt.geom.Rectangle2D caixa = t.getBounds2D();
                area.lineTo(caixa.getMaxX(), base);
                area.lineTo(caixa.getMinX(), base);
                area.closePath();
                g.setPaint(new GradientPaint(0, plotY, new Color(cor.getRed(), cor.getGreen(), cor.getBlue(), 70),
                        0, base, new Color(cor.getRed(), cor.getGreen(), cor.getBlue(), 0)));
                g.fill(area);
            }
            g.setColor(cor);
            g.setStroke(new BasicStroke(preencher ? 3f : 2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(t);
        }
        // pontos: só quando há poucos (senão vira poluição) ou no ponto do mouse
        boolean todos = valores.size() <= 16;
        for (int i = 0; i < valores.size(); i++) {
            Double v = valores.get(i);
            if (v == null || (!todos && i != hover)) {
                continue;
            }
            double x = xDe(i, plotX, plotW);
            double y = plotY + plotH - plotH * (v / topoValor);
            double r = i == hover ? 5.5 : 3.5;
            g.setColor(Tema.CARTAO);
            g.fill(new Ellipse2D.Double(x - r - 1.5, y - r - 1.5, (r + 1.5) * 2, (r + 1.5) * 2));
            g.setColor(cor);
            g.fill(new Ellipse2D.Double(x - r, y - r, r * 2, r * 2));
        }
    }

    private void desenharLegenda(Graphics2D g, int plotX, int w) {
        g.setFont(Tema.fonte(Font.BOLD, 13));
        FontMetrics fm = g.getFontMetrics();
        int x = plotX;
        int y = 16;
        List<DadosGrafico.Serie> series = dados.series();
        for (int s = 0; s < series.size(); s++) {
            String nome = series.get(s).nome();
            int larg = 18 + fm.stringWidth(nome) + 22;
            if (x + larg > w && x > plotX) {
                break; // sem espaço: as demais aparecem no balão do mouse
            }
            g.setColor(CORES[s % CORES.length]);
            g.fillRoundRect(x, y - 5, 12, 12, 6, 6);
            g.setColor(Tema.BRANCO);
            g.drawString(nome, x + 18, y + 5);
            x += larg;
        }
    }

    private void desenharBalao(Graphics2D g, int i, double topoValor, int plotX, int plotY, int plotW, int plotH, int w) {
        List<DadosGrafico.Serie> series = dados.series();
        List<String> linhas = new ArrayList<>();
        List<Color> cores = new ArrayList<>();
        for (int s = 0; s < series.size(); s++) {
            Double v = series.get(s).valores().get(i);
            if (v == null) {
                continue;
            }
            linhas.add(series.get(s).nome() + ": " + texto(v, false));
            cores.add(CORES[s % CORES.length]);
        }
        if (linhas.isEmpty()) {
            return;
        }
        String titulo = dados.completos().get(i);
        g.setFont(Tema.fonte(Font.BOLD, 13));
        FontMetrics fmT = g.getFontMetrics();
        g.setFont(Tema.fonte(Font.PLAIN, 13));
        FontMetrics fmL = g.getFontMetrics();
        int larg = fmT.stringWidth(titulo);
        for (String l : linhas) {
            larg = Math.max(larg, 18 + fmL.stringWidth(l));
        }
        int bw = larg + 28, bh = 34 + linhas.size() * 20;
        int gx = (int) Math.round(xDe(i, plotX, plotW));
        int bx = gx + 14;
        if (bx + bw > w - 4) {
            bx = gx - 14 - bw;
        }
        bx = Math.max(4, bx);
        int by = plotY + 6;
        if (by + bh > plotY + plotH) {
            by = Math.max(2, plotY + plotH - bh);
        }
        g.setStroke(new BasicStroke(1.5f));
        g.setColor(new Color(0x242424));
        g.fillRoundRect(bx, by, bw, bh, 16, 16);
        g.setColor(new Color(255, 214, 10, 150));
        g.drawRoundRect(bx, by, bw, bh, 16, 16);
        g.setFont(Tema.fonte(Font.BOLD, 13));
        g.setColor(Tema.BRANCO);
        g.drawString(titulo, bx + 14, by + 22);
        g.setFont(Tema.fonte(Font.PLAIN, 13));
        for (int k = 0; k < linhas.size(); k++) {
            int ly = by + 22 + 20 * (k + 1);
            g.setColor(cores.get(k));
            g.fillRoundRect(bx + 14, ly - 9, 10, 10, 5, 5);
            g.setColor(Tema.CINZA);
            g.drawString(linhas.get(k), bx + 32, ly);
        }
    }
}
