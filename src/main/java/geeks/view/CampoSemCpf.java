package geeks.view;

import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Font;

/**
 * Campo de CPF com a opção "Sem CPF" ao lado do rótulo: marcada, o campo fica vazio e desabilitado
 * (o cliente ou o responsável não quis informar). Usado no cadastro e na edição do cliente.
 */
final class CampoSemCpf {
    private CampoSemCpf() {
    }

    /** Caixinha "Sem CPF" pequena, para o fundo escuro do formulário. */
    static CaixaMarcacao caixa() {
        CaixaMarcacao c = new CaixaMarcacao("Sem CPF", true);
        c.setFont(Tema.fonte(Font.BOLD, 13));
        c.setBorder(new javax.swing.border.EmptyBorder(0, 6, 0, 2));
        c.setToolTipText("Marque se a pessoa não quiser informar o CPF.");
        return c;
    }

    /** Rótulo à esquerda, "Sem CPF" à direita e o campo embaixo. */
    static JPanel montar(String rotulo, CampoGeeks campo, CaixaMarcacao semCpf) {
        JPanel topo = Componentes.transparente(new BorderLayout());
        topo.add(Componentes.rotulo(rotulo, Font.BOLD, 14, Tema.BRANCO), BorderLayout.WEST);
        topo.add(semCpf, BorderLayout.EAST);
        JPanel p = Componentes.transparente(new BorderLayout(0, 6));
        p.add(topo, BorderLayout.NORTH);
        p.add(campo, BorderLayout.CENTER);
        semCpf.addItemListener(e -> aplicar(semCpf, campo));
        aplicar(semCpf, campo);
        return p;
    }

    /** Volta ao normal (campo habilitado, caixa desmarcada). */
    static void desmarcar(CaixaMarcacao semCpf, CampoGeeks campo) {
        semCpf.setSelected(false);
        aplicar(semCpf, campo);
    }

    private static void aplicar(CaixaMarcacao semCpf, CampoGeeks campo) {
        boolean sem = semCpf.isSelected();
        if (sem) {
            campo.setText("");
        }
        campo.setEnabled(!sem);
        campo.repaint();
    }
}
