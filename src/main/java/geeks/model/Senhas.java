package geeks.model;

import org.mindrot.jbcrypt.BCrypt;

/**
 * Hash BCrypt das senhas dos funcionários (usado pelo login, pela tela Funcionários e pelas tools).
 * O jbcrypt só aceita String: a senha passa por uma String imutável que não dá para apagar da
 * memória. Quem chama deve limpar o próprio char[] depois (Arrays.fill).
 */
public final class Senhas {
    /** Custo do BCrypt das senhas gravadas. */
    public static final int CUSTO = 11;

    /**
     * Hash usado quando o login não existe: mesmo custo dos hashes reais, para o tempo de
     * resposta não revelar se o usuário existe. Gerado uma vez, com texto aleatório.
     */
    static final String HASH_FALSO = BCrypt.hashpw(Long.toHexString(new java.security.SecureRandom().nextLong()),
            BCrypt.gensalt(CUSTO));

    private Senhas() {
    }

    /** Gera o hash BCrypt (custo 11) de uma senha. */
    public static String gerarHash(char[] senha) {
        return BCrypt.hashpw(new String(senha), BCrypt.gensalt(CUSTO));
    }

    /** Confere a senha com o hash gravado; hash em formato inválido conta como senha errada. */
    public static boolean confere(char[] senha, String hash) {
        try {
            return BCrypt.checkpw(new String(senha), hash);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Custo (rounds) de um hash BCrypt, ex.: "$2a$11$..." -> 11. */
    static int custoDe(String hash) {
        return Integer.parseInt(hash.substring(4, 6));
    }
}
