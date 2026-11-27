package geeks.model;

/**
 * O Clube Geeks tem um único plano. Aqui fica só o nome; o id e a mensalidade vêm da tabela
 * plano_clube ({@link PlanoClube}, lido pelo GeeksModel).
 */
public enum Plano {
    NENHUM("Sem plano"),
    CLUBE("Clube Geeks");

    private final String nome;

    Plano(String nome) {
        this.nome = nome;
    }

    public String getNome() {
        return nome;
    }

    // Benefícios de EXEMPLO: definir com o cliente
    public String[] getBeneficios() {
        return new String[]{"Ganhe uma hora diária grátis em qualquer aparelho!", "Tenha acesso a descontos exclusivos!"};
    }
}
