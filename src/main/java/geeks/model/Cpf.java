package geeks.model;

/** Regras do CPF (11 dígitos com os dois dígitos verificadores). Sem banco: testável sozinha. */
public final class Cpf {
    private Cpf() {
    }

    /** Só os números do texto digitado (tira pontos, traço e espaços); "" se nulo. */
    public static String numeros(String texto) {
        return texto == null ? "" : texto.replaceAll("\\D", "");
    }

    /** true se tem 11 números, não é repetido (111.111.111-11) e os verificadores conferem. */
    public static boolean valido(String cpf) {
        String n = numeros(cpf);
        if (n.length() != 11 || n.chars().distinct().count() == 1) {
            return false;
        }
        return digito(n, 9) == n.charAt(9) - '0' && digito(n, 10) == n.charAt(10) - '0';
    }

    private static int digito(String cpf, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (cpf.charAt(i) - '0') * (tamanho + 1 - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }
}
