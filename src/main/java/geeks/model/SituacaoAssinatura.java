package geeks.model;

/** Valores de assinatura_clube.situacao. */
public enum SituacaoAssinatura {
    ATIVA, CANCELADA;

    /** O valor entre aspas simples, para usar em SQL. */
    public String sql() {
        return "'" + name() + "'";
    }
}
