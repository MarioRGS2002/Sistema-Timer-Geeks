package geeks.model;

/** Valores de reserva.status_reserva (CHECK ck_reserva_status, migration V6). */
public enum StatusReserva {
    PENDENTE_ENTRADA, CONFIRMADA, CONCLUIDA, CANCELADA, NAO_COMPARECEU;

    /** Reserva ainda ativa (o cliente não chegou nem desistiu), para usar em SQL: IN (...). */
    public static final String ATIVAS_SQL = "('" + PENDENTE_ENTRADA + "','" + CONFIRMADA + "')";

    /** O valor entre aspas simples, para usar em SQL. */
    public String sql() {
        return "'" + name() + "'";
    }
}
