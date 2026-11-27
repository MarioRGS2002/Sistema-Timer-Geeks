package geeks.model;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Categoria visual do equipamento (cor e ícone na interface). NÃO guarda preço nem id:
 * esses dados ficam em {@link TipoEquipamento}, lido da tabela tipo_equipamento.
 */
public enum TipoDispositivo {
    PC("PC"),
    PLAYSTATION("PlayStation"),
    SWITCH("Nintendo Switch"),
    XADREZ("Xadrez");

    private final String rotulo;

    TipoDispositivo(String rotulo) {
        this.rotulo = rotulo;
    }

    public String getRotulo() {
        return rotulo;
    }

    /**
     * Categoria para o nome gravado em tipo_equipamento.nome (ex.: "Nintendo Switch").
     * Nome desconhecido usa o ícone de PC (só a aparência; o preço é do próprio tipo).
     */
    public static TipoDispositivo doNome(String nome) {
        String n = normalizar(nome);
        for (TipoDispositivo t : values()) {
            if (normalizar(t.rotulo).equals(n) || normalizar(t.name()).equals(n)) {
                return t;
            }
        }
        // palavras inteiras: "PS5", "PS 4", "Playstation 5" (e não "laptops")
        if (n.contains("playstation") || n.matches(".*\\bps ?\\d?\\b.*")) {
            return PLAYSTATION;
        }
        if (n.contains("switch") || n.contains("nintendo")) {
            return SWITCH;
        }
        if (n.contains("xadrez")) {
            return XADREZ;
        }
        return PC;
    }

    private static String normalizar(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").trim().toLowerCase(Locale.ROOT);
    }
}
