package geeks.model;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Hora do sistema num só lugar. As regras usam Relogio.agora()/hoje() em vez de LocalDateTime.now(),
 * para os testes poderem fixar a data e a hora (usar(Clock.fixed(...))).
 */
public final class Relogio {
    private static volatile Clock clock = Clock.systemDefaultZone();

    private Relogio() {
    }

    public static LocalDateTime agora() {
        return LocalDateTime.now(clock);
    }

    public static LocalDate hoje() {
        return LocalDate.now(clock);
    }

    /** Só para testes: troca o relógio. */
    public static void usar(Clock novo) {
        clock = Objects.requireNonNull(novo);
    }

    /** Só para testes: volta ao relógio do computador. */
    public static void doSistema() {
        clock = Clock.systemDefaultZone();
    }
}
