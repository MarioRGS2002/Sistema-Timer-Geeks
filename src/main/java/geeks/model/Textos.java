package geeks.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;

/**
 * Nomes de dias e meses e valores em reais, escritos à mão em português.
 * O Java embutido no instalador não traz os dados de idioma (jdk.localedata): com
 * Locale("pt","BR") ele mostrava "Wed", "Dec" e "R$ 0.00". Aqui não depende disso.
 */
public final class Textos {
    private static final String[] DIAS = {"segunda-feira", "terça-feira", "quarta-feira", "quinta-feira",
            "sexta-feira", "sábado", "domingo"};
    private static final String[] DIAS_CURTOS = {"Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"};
    private static final String[] MESES = {"janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro"};
    private static final String[] MESES_CURTOS = {"jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set",
            "out", "nov", "dez"};

    private Textos() {
    }

    /** "segunda-feira" ... "domingo". */
    public static String dia(DayOfWeek d) {
        return DIAS[d.getValue() - 1];
    }

    /** "Seg" ... "Dom". */
    public static String diaCurto(DayOfWeek d) {
        return DIAS_CURTOS[d.getValue() - 1];
    }

    /** "janeiro" ... "dezembro". */
    public static String mes(Month m) {
        return MESES[m.getValue() - 1];
    }

    /** "jan" ... "dez". */
    public static String mesCurto(Month m) {
        return MESES_CURTOS[m.getValue() - 1];
    }

    /** Primeira letra maiúscula. */
    public static String maiuscula(String s) {
        return s == null || s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** "Quarta-feira, 2 de dezembro". */
    public static String dataExtenso(LocalDate d) {
        return maiuscula(dia(d.getDayOfWeek())) + ", " + d.getDayOfMonth() + " de " + mes(d.getMonth());
    }

    /** "Qua, 2 de dez". */
    public static String dataCurta(LocalDate d) {
        return diaCurto(d.getDayOfWeek()) + ", " + d.getDayOfMonth() + " de " + mesCurto(d.getMonth());
    }

    /** "02/12/2026". */
    public static String data(LocalDate d) {
        return String.format("%02d/%02d/%04d", d.getDayOfMonth(), d.getMonthValue(), d.getYear());
    }

    /** "R$ 1.234,50" (negativo: "-R$ 10,00"). */
    public static String moeda(BigDecimal valor) {
        if (valor == null) {
            return "-";
        }
        BigDecimal v = valor.setScale(2, RoundingMode.HALF_UP);
        boolean negativo = v.signum() < 0;
        String s = v.abs().toPlainString();
        int ponto = s.indexOf('.');
        String inteiro = s.substring(0, ponto);
        String centavos = s.substring(ponto + 1);
        StringBuilder milhar = new StringBuilder();
        for (int i = 0; i < inteiro.length(); i++) {
            if (i > 0 && (inteiro.length() - i) % 3 == 0) {
                milhar.append('.');
            }
            milhar.append(inteiro.charAt(i));
        }
        return (negativo ? "-" : "") + "R$ " + milhar + "," + centavos;
    }

    /** "1.234" (inteiro com separador de milhar). */
    public static String inteiro(long n) {
        String s = Long.toString(Math.abs(n));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) {
                b.append('.');
            }
            b.append(s.charAt(i));
        }
        return (n < 0 ? "-" : "") + b;
    }

    /** Número com uma casa decimal e vírgula: 1,5. Inteiro fica sem casa: 3. */
    public static String decimal1(double v) {
        long arred = Math.round(Math.abs(v) * 10);
        String sinal = v < 0 && arred != 0 ? "-" : "";
        if (arred % 10 == 0) {
            return sinal + inteiro(arred / 10);
        }
        return sinal + inteiro(arred / 10) + "," + (arred % 10);
    }
}
