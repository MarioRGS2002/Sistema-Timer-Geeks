package geeks.model;

import java.time.LocalDate;

/** Período do histórico de preços na tela Loja: um mês (dia a dia) ou um ano (mês a mês). */
public enum PeriodoPreco {
    MES("Mês"), ANO("Ano");

    private final String rotulo;

    PeriodoPreco(String rotulo) {
        this.rotulo = rotulo;
    }

    public String getRotulo() {
        return rotulo;
    }

    public LocalDate inicio(LocalDate ref) {
        return this == MES ? ref.withDayOfMonth(1) : ref.withDayOfYear(1);
    }

    public LocalDate deslocar(LocalDate ref, int passos) {
        return this == MES ? ref.plusMonths(passos) : ref.plusYears(passos);
    }

    /** Primeiro dia do período seguinte. */
    public LocalDate fim(LocalDate ref) {
        return inicio(deslocar(ref, 1));
    }
}
