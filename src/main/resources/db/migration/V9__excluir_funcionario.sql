-- ============================================================
-- GEEKS - V9: excluir funcionário que não trabalha mais na loja
-- ============================================================
-- O funcionário NÃO é apagado (sessões, pagamentos e estornos guardam quem
-- fez): ao excluir, a aplicação marca removido_em, desativa, troca a senha por
-- uma impossível e libera o login (vira "removido-<id>"). Some da lista de
-- funcionários e não pode ser reativado; o nome continua no histórico.
-- NUNCA editar esta migration depois de aplicada.
-- ============================================================

ALTER TABLE funcionario
  ADD COLUMN removido_em DATETIME NULL AFTER ativo;
