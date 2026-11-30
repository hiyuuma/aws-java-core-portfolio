insert into customers (customer_code, name, billing_address, closing_day_type) values
('C-0001', '株式会社東北商会', '宮城県仙台市青葉区一番町1-1-1', 'END_OF_MONTH'),
('C-0002', '関西食品販売株式会社', '大阪府大阪市北区梅田2-2-2', 'DAY_20'),
('C-0003', '九州リテール株式会社', '福岡県福岡市博多区博多駅前3-3-3', 'END_OF_MONTH');

insert into products (product_code, name, unit_price, tax_rate_type) values
('P-0001', '業務用米 10kg', 4800.00, 'REDUCED'),
('P-0002', '精製水 2L x 6本', 980.00, 'STANDARD'),
('P-0003', '業務用小麦粉 5kg', 1580.00, 'REDUCED'),
('P-0004', '保存容器セット', 3200.00, 'STANDARD'),
('P-0005', '厨房用洗剤 4L', 2450.00, 'STANDARD');

insert into stocks (product_id, warehouse_code, quantity, allocated_quantity, safety_stock) values
(1, 'TOKYO', 120, 12, 30),
(2, 'TOKYO', 42, 8, 20),
(3, 'OSAKA', 15, 5, 20),
(4, 'TOKYO', 60, 0, 15),
(5, 'OSAKA', 8, 2, 10);

insert into orders (order_number, customer_id, order_date, due_date, status, total_amount) values
('SO-20251128-001', 1, date '2025-11-28', date '2025-12-02', 'SHIPPED', 14260.00),
('SO-20251129-001', 2, date '2025-11-29', date '2025-12-03', 'ALLOCATED', 4740.00),
('SO-20251130-001', 3, date '2025-11-30', date '2025-12-05', 'ALLOCATING', 9600.00);

insert into order_items (order_id, product_id, quantity, unit_price, allocation_status) values
(1, 1, 2, 4800.00, 'ALLOCATED'),
(1, 2, 5, 980.00, 'ALLOCATED'),
(2, 3, 3, 1580.00, 'ALLOCATED'),
(3, 1, 2, 4800.00, 'WAITING');
