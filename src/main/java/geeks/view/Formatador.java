package geeks.view;

import geeks.model.Textos;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

/** Formatação para a tela, sempre em português (não depende dos dados de idioma do Java). */
public final class Formatador {
    private Formatador() {
    }

    public static String moeda(BigDecimal valor) {
        return Textos.moeda(valor);
    }

    public static String duracao(Duration d) {
        return d.toHours() + "h " + String.format("%02d", d.toMinutesPart()) + "min";
    }

    public static String cpf(String c) {
        if (c == null || c.length() != 11) {
            return c;
        }
        return c.substring(0, 3) + "." + c.substring(3, 6) + "." + c.substring(6, 9) + "-" + c.substring(9);
    }

    /** "CPF 111.444.777-35" ou "Sem CPF" (cliente cadastrado sem CPF). */
    public static String rotuloCpf(String c) {
        return c == null || c.isBlank() ? "Sem CPF" : "CPF " + cpf(c);
    }

    public static String dataHora(LocalDateTime d) {
        return d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
    }

    public static String dataExtenso(LocalDate d) {
        return Textos.dataExtenso(d);
    }

    public static String mes(YearMonth m) {
        return Textos.maiuscula(Textos.mes(m.getMonth())) + " " + m.getYear();
    }
}
