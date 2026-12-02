-- ============================================================
-- GEEKS - V10: histórico dos preços (tela Loja)
-- ============================================================
-- Cada vez que o gerente muda um preço (valor da hora de um tipo de
-- equipamento ou a mensalidade do Clube), fica uma linha com o valor novo,
-- quando e quem mudou. O preço em vigor numa data é o da última linha até ela.
-- Os preços de hoje entram como ponto de partida (sem funcionário).
-- Nada é apagado nem alterado.
-- NUNCA editar esta migration depois de aplicada.
-- ============================================================

CREATE TABLE historico_preco (
  id_historico   INT NOT NULL AUTO_INCREMENT,
  item           VARCHAR(60) NOT NULL,
  tipo_preco     VARCHAR(12) NOT NULL,
  valor          DECIMAL(10,2) NOT NULL,
  data_hora      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  id_funcionario INT NULL,
  PRIMARY KEY (id_historico),
  INDEX idx_historico_preco_data (data_hora),
  CONSTRAINT fk_historico_preco_funcionario
    FOREIGN KEY (id_funcionario) REFERENCES funcionario(id_funcionario),
  CONSTRAINT ck_historico_preco_tipo CHECK (tipo_preco IN ('HORA','MENSALIDADE')),
  CONSTRAINT ck_historico_preco_valor CHECK (valor >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ponto de partida: os preços atuais
INSERT INTO historico_preco (item, tipo_preco, valor)
  SELECT nome, 'HORA', valor_hora FROM tipo_equipamento ORDER BY id_tipo;
INSERT INTO historico_preco (item, tipo_preco, valor)
  SELECT nome_plano, 'MENSALIDADE', valor_mensalidade FROM plano_clube;
