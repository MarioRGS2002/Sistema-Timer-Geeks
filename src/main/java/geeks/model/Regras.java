package geeks.model;

import java.math.BigDecimal;
import java.util.logging.Logger;

/**
 * Constantes de regra de negócio que NÃO ficam no banco. Podem ser trocadas ao iniciar o
 * sistema com -Dgeeks.janelaMinutos=... etc. Valores padrão a confirmar com a loja.
 * Valor inválido ou fora da faixa é ignorado (fica o padrão) e gera aviso no log.
 */
public final class Regras {
    private static final Logger LOG = Logger.getLogger(Regras.class.getName());

    /** Janela de folga J entre reservas e sessões, em minutos. */
    public static final int JANELA_MINUTOS = inteiro("geeks.janelaMinutos", 60, 0, 24 * 60);
    /** Aviso de reserva próxima, em minutos antes do início. */
    public static final int ALERTA_RESERVA_MINUTOS = inteiro("geeks.alertaReservaMinutos", 10, 0, 24 * 60);
    /** Sessão encerrada em até estes segundos foi aberta por engano: não cobra nem gasta hora grátis/crédito. */
    public static final int TOLERANCIA_ENGANO_SEGUNDOS = inteiro("geeks.toleranciaEnganoSegundos", 120, 0, 3600);
    /** Sessão de tempo livre com mais horas que isto gera aviso ("o cliente ainda está aí?"). */
    public static final int SESSAO_LONGA_HORAS = inteiro("geeks.sessaoLongaHoras", 6, 1, 48);
    /** Encerrar com horário de saída mais antigo que isto (minutos) é correção: só o gerente. */
    public static final int TOLERANCIA_CORRECAO_MINUTOS = 15;
    /** Duração da reserva quando a tela informa só o horário de início (a tela não pede o fim). */
    public static final int DURACAO_RESERVA_MINUTOS = inteiro("geeks.duracaoReservaMinutos", 60, 30, 12 * 60);
    /** Horário de funcionamento da loja (gráfico do dia no Faturamento): abre e fecha, em horas. */
    public static final int HORA_ABRE = inteiro("geeks.horaAbre", 9, 0, 23);
    public static final int HORA_FECHA = inteiro("geeks.horaFecha", 22, 1, 24);
    /** Entrada mínima da reserva (% do valor previsto). */
    public static final BigDecimal PERCENTUAL_ENTRADA = decimal("geeks.percentualEntrada", "50.00", "0.00", "100.00");
    /**
     * Forma de pagamento usada enquanto a tela não pergunta a forma (decisão provisória
     * registrada nas pendências do front).
     */
    public static final String FORMA_PAGAMENTO_PADRAO = System.getProperty("geeks.formaPagamentoPadrao", "Dinheiro");

    private Regras() {
    }

    /** Lê -Dchave como inteiro em [min, max]; senão devolve o padrão. */
    static int inteiro(String chave, int padrao, int min, int max) {
        String v = System.getProperty(chave);
        if (v == null || v.isBlank()) {
            return padrao;
        }
        try {
            int n = Integer.parseInt(v.trim());
            if (n >= min && n <= max) {
                return n;
            }
        } catch (NumberFormatException e) {
            // cai no aviso abaixo
        }
        LOG.warning(() -> chave + "=" + v + " inválido (use de " + min + " a " + max + "); usando " + padrao);
        return padrao;
    }

    /** Lê -Dchave como decimal em [min, max]; senão devolve o padrão. */
    static BigDecimal decimal(String chave, String padrao, String min, String max) {
        BigDecimal p = new BigDecimal(padrao);
        String v = System.getProperty(chave);
        if (v == null || v.isBlank()) {
            return p;
        }
        try {
            BigDecimal n = new BigDecimal(v.trim().replace(',', '.'));
            if (n.compareTo(new BigDecimal(min)) >= 0 && n.compareTo(new BigDecimal(max)) <= 0) {
                return n.setScale(2, java.math.RoundingMode.HALF_UP);
            }
        } catch (NumberFormatException e) {
            // cai no aviso abaixo
        }
        LOG.warning(() -> chave + "=" + v + " inválido (use de " + min + " a " + max + "); usando " + padrao);
        return p;
    }
}
