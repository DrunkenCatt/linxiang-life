-- Apply once to a database created before RabbitMQ order processing.
ALTER TABLE tb_voucher_order ADD UNIQUE KEY uq_voucher_order_user (voucher_id, user_id);
