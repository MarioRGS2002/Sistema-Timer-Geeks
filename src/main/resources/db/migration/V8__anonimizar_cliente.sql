-- ============================================================
-- GEEKS - V8: apagar os dados pessoais de um cliente (LGPD)
-- ============================================================
-- O cliente NÃO é apagado (o histórico de sessões, pagamentos e estornos
-- precisa continuar fechando): os dados pessoais são trocados por valores
-- neutros (anonimização), feito pela aplicação numa transação, só por GERENTE.
--   cliente: nome "Cliente removido #id", sem CPF/telefone/apelido, nascimento
--            vira 01/01 do mesmo ano, ativo = 0, anonimizado_em = quando.
--   responsavel: nome neutro, sem CPF, telefone e parentesco.
-- Com o CPF em NULL, a pessoa pode se cadastrar de novo (cliente novo).
-- O DELETE em reserva (V4) deixa de ser necessário: cancelar é UPDATE.
-- NUNCA editar esta migration depois de aplicada.
-- ============================================================

ALTER TABLE cliente
  ADD COLUMN anonimizado_em DATETIME NULL AFTER ativo;

-- responsável anonimizado fica sem CPF
ALTER TABLE responsavel DROP CHECK ck_responsavel_cpf;
ALTER TABLE responsavel MODIFY cpf CHAR(11) NULL;
ALTER TABLE responsavel ADD CONSTRAINT ck_responsavel_cpf CHECK (cpf IS NULL OR cpf REGEXP '^[0-9]{11}$');

-- a aplicação não apaga mais nada (cancelar reserva = status CANCELADA)
REVOKE IF EXISTS DELETE ON reserva FROM 'geeks_app'@'localhost' IGNORE UNKNOWN USER;
