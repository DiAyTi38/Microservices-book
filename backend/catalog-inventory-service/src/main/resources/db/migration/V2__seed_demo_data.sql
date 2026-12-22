-- ============================================================================
-- Pandora Library - Catalog & Inventory Service (S2: pandora_catalog_db)
-- V2: Cross-DB aligned demo seed data (10 books, 30 physical copies)
-- Aligned with S3 (loans), S4 (fines), and S5 (notifications)
-- ============================================================================

INSERT INTO authors (id, name, nationality, biography) VALUES
    (1, 'Joshua Bloch', 'American', 'Software engineer and technology author, known for Effective Java and Java Collections Framework.'),
    (2, 'Robert C. Martin', 'American', 'Software engineer and instructor, co-author of the Agile Manifesto and Clean Code series.'),
    (3, 'Martin Kleppmann', 'German', 'Researcher in distributed systems and author of Designing Data-Intensive Applications.'),
    (4, 'Erich Gamma', 'Swiss', 'Computer scientist and co-author of Design Patterns: Elements of Reusable Object-Oriented Software.'),
    (5, 'Chris Richardson', 'British', 'Microservices architect and creator of Cloud Foundry, author of Microservices Patterns.'),
    (6, 'Eric Evans', 'American', 'Software design thought leader and author of Domain-Driven Design.'),
    (7, 'Craig Walls', 'American', 'Principal engineer and author of Spring in Action.'),
    (8, 'Daniel Kahneman', 'Israeli-American', 'Nobel laureate psychologist and economist, author of Thinking, Fast and Slow.'),
    (9, 'Peter Thiel', 'American', 'Entrepreneur and investor, co-author of Zero to One.'),
    (10, 'Andrew Hunt', 'American', 'Programmer and co-author of The Pragmatic Programmer.')
ON CONFLICT (id) DO NOTHING;

INSERT INTO categories (id, name, slug, ddc_prefix, description) VALUES
    (1, 'Công nghệ phần mềm', 'cong-nghe-phan-mem', '005.1', 'Kỹ thuật lập trình, thiết kế phần mềm và mẫu kiến trúc'),
    (2, 'Hệ thống phân tán & Microservices', 'he-thong-phan-tan', '004.6', 'Kiến trúc microservices, cơ sở dữ liệu phân tán và khả năng chịu lỗi'),
    (3, 'Kinh tế & Khởi nghiệp', 'kinh-te-khoi-nghiep', '330', 'Kinh tế học hành vi, quản trị sản phẩm và chiến lược khởi nghiệp'),
    (4, 'Tâm lý & Tư duy', 'tam-ly-tu-duy', '153', 'Khoa học nhận thức, ra quyết định và tư duy phản biện')
ON CONFLICT (id) DO NOTHING;

INSERT INTO books (
    id, isbn, title, subtitle, author_id, category_id,
    publisher, published_year, ddc_code, shelf_location,
    description, cover_image_url, featured
) VALUES
    (
        1,
        '9780134685991',
        'Effective Java (3rd Edition)',
        'Best Practices for the Java Platform',
        1, 1, 'Addison-Wesley', 2018, '005.133', 'Floor 2 / Tech / Shelf 01',
        'Hướng dẫn toàn diện 90 quy tắc thực hành tốt nhất cho lập trình viên Java hiện đại.',
        'https://covers.openlibrary.org/b/isbn/9780134685991-L.jpg',
        TRUE
    ),
    (
        2,
        '9780132350884',
        'Clean Code',
        'A Handbook of Agile Software Craftsmanship',
        2, 1, 'Prentice Hall', 2008, '005.1', 'Floor 2 / Tech / Shelf 01',
        'Nguyên tắc viết mã nguồn sạch, dễ đọc, dễ bảo trì và tái cấu trúc hiệu quả.',
        'https://covers.openlibrary.org/b/isbn/9780132350884-L.jpg',
        FALSE
    ),
    (
        3,
        '9781449373320',
        'Designing Data-Intensive Applications',
        'The Big Ideas Behind Reliable, Scalable, and Maintainable Systems',
        3, 2, 'O''Reilly Media', 2017, '005.74', 'Floor 2 / Tech / Shelf 02',
        'Phân tích chuyên sâu về lưu trữ, sao chép, phân mảnh và xử lý dữ liệu quy mô lớn.',
        'https://covers.openlibrary.org/b/isbn/9781449373320-L.jpg',
        TRUE
    ),
    (
        4,
        '9780201633610',
        'Design Patterns (GoF)',
        'Elements of Reusable Object-Oriented Software',
        4, 1, 'Addison-Wesley', 1994, '005.12', 'Floor 2 / Tech / Shelf 01',
        '23 mẫu thiết kế kinh điển trong lập trình hướng đối tượng.',
        'https://covers.openlibrary.org/b/isbn/9780201633610-L.jpg',
        FALSE
    ),
    (
        5,
        '9781617294549',
        'Microservices Patterns',
        'With Examples in Java',
        5, 2, 'Manning Publications', 2018, '004.65', 'Floor 2 / Tech / Shelf 02',
        'Các mẫu thiết kế Saga, API Gateway, Event Sourcing và CQRS cho kiến trúc Microservices.',
        'https://covers.openlibrary.org/b/isbn/9781617294549-L.jpg',
        TRUE
    ),
    (
        6,
        '9780321125217',
        'Domain-Driven Design',
        'Tackling Complexity in the Heart of Software',
        6, 1, 'Addison-Wesley', 2003, '005.12', 'Floor 2 / Tech / Shelf 03',
        'Thiết kế phần mềm dựa trên miền nghiệp vụ với Bounded Context và Aggregate.',
        'https://covers.openlibrary.org/b/isbn/9780321125217-L.jpg',
        FALSE
    ),
    (
        7,
        '9781617297571',
        'Spring in Action (6th Edition)',
        'Covers Spring 5.3 and Spring Boot 2.x/3.x',
        7, 2, 'Manning Publications', 2022, '005.2762', 'Floor 2 / Tech / Shelf 03',
        'Thực hành xây dựng ứng dụng web và dịch vụ RESTful với Spring Boot.',
        'https://covers.openlibrary.org/b/isbn/9781617297571-L.jpg',
        FALSE
    ),
    (
        8,
        '9780374533557',
        'Thinking, Fast and Slow',
        'Two Systems That Drive the Way We Think',
        8, 4, 'Farrar, Straus and Giroux', 2011, '153.4', 'Floor 3 / Biz / Shelf 05',
        'Khám phá Hệ thống 1 và Hệ thống 2 trong tư duy và kinh tế học hành vi.',
        'https://covers.openlibrary.org/b/isbn/9780374533557-L.jpg',
        FALSE
    ),
    (
        9,
        '9780804139298',
        'Zero to One',
        'Notes on Startups, or How to Build the Future',
        9, 3, 'Crown Business', 2014, '338.04', 'Floor 3 / Biz / Shelf 04',
        'Tư duy đổi mới sáng tạo từ 0 đến 1 và xây dựng sản phẩm công nghệ đột phá.',
        'https://covers.openlibrary.org/b/isbn/9780804139298-L.jpg',
        FALSE
    ),
    (
        10,
        '9780135957059',
        'The Pragmatic Programmer (20th Anniversary Edition)',
        'Your Journey to Mastery',
        10, 1, 'Addison-Wesley', 2019, '005.1', 'Floor 2 / Tech / Shelf 01',
        'Những bài học thực tiễn giúp lập trình viên nâng cao tay nghề và tư duy hệ thống.',
        'https://covers.openlibrary.org/b/isbn/9780135957059-L.jpg',
        FALSE
    )
ON CONFLICT (id) DO NOTHING;

-- 30 physical copies (BC-0001 .. BC-0030):
--   BC-0001 -> Loan #1 (Effective Java, reader1, BORROWED)
--   BC-0003 -> Loan #2 (Clean Code, reader2, BORROWED)
--   BC-0005 -> Loan #4 (DDIA, reader4, BORROWED / Overdue 9d)
--   BC-0007 -> Loan #3 (Design Patterns, reader3, BORROWED)
--   BC-0009 -> Microservices Patterns (AVAILABLE for live demo checkout)
--   Book 10 (BC-0028..BC-0030) -> 0 AVAILABLE copies (HELD/MAINTENANCE) for reserve UI demo
INSERT INTO book_copies (id, book_id, barcode, status, shelf_location, condition_note) VALUES
    (1,  1,  'BC-0001', 'BORROWED',    'Floor 2 / Tech / Shelf 01', 'Good'),
    (2,  1,  'BC-0002', 'AVAILABLE',   'Floor 2 / Tech / Shelf 01', 'Good'),
    (3,  2,  'BC-0003', 'BORROWED',    'Floor 2 / Tech / Shelf 01', 'Good'),
    (4,  2,  'BC-0004', 'AVAILABLE',   'Floor 2 / Tech / Shelf 01', 'Like New'),
    (5,  3,  'BC-0005', 'BORROWED',    'Floor 2 / Tech / Shelf 02', 'Good'),
    (6,  3,  'BC-0006', 'AVAILABLE',   'Floor 2 / Tech / Shelf 02', 'Good'),
    (7,  4,  'BC-0007', 'BORROWED',    'Floor 2 / Tech / Shelf 01', 'Good'),
    (8,  4,  'BC-0008', 'AVAILABLE',   'Floor 2 / Tech / Shelf 01', 'Good'),
    (9,  5,  'BC-0009', 'AVAILABLE',   'Floor 2 / Tech / Shelf 02', 'New'),
    (10, 5,  'BC-0010', 'AVAILABLE',   'Floor 2 / Tech / Shelf 02', 'New'),
    (11, 1,  'BC-0011', 'AVAILABLE',   'Floor 2 / Tech / Shelf 01', 'Good'),
    (12, 2,  'BC-0012', 'AVAILABLE',   'Floor 2 / Tech / Shelf 01', 'Good'),
    (13, 3,  'BC-0013', 'AVAILABLE',   'Floor 2 / Tech / Shelf 02', 'Good'),
    (14, 4,  'BC-0014', 'AVAILABLE',   'Floor 2 / Tech / Shelf 01', 'Fair'),
    (15, 5,  'BC-0015', 'AVAILABLE',   'Floor 2 / Tech / Shelf 02', 'New'),
    (16, 6,  'BC-0016', 'AVAILABLE',   'Floor 2 / Tech / Shelf 03', 'Good'),
    (17, 6,  'BC-0017', 'AVAILABLE',   'Floor 2 / Tech / Shelf 03', 'Good'),
    (18, 6,  'BC-0018', 'AVAILABLE',   'Floor 2 / Tech / Shelf 03', 'Good'),
    (19, 7,  'BC-0019', 'AVAILABLE',   'Floor 2 / Tech / Shelf 03', 'New'),
    (20, 7,  'BC-0020', 'AVAILABLE',   'Floor 2 / Tech / Shelf 03', 'New'),
    (21, 7,  'BC-0021', 'AVAILABLE',   'Floor 2 / Tech / Shelf 03', 'Good'),
    (22, 8,  'BC-0022', 'AVAILABLE',   'Floor 3 / Biz / Shelf 05',  'Good'),
    (23, 8,  'BC-0023', 'AVAILABLE',   'Floor 3 / Biz / Shelf 05',  'Good'),
    (24, 8,  'BC-0024', 'AVAILABLE',   'Floor 3 / Biz / Shelf 05',  'Good'),
    (25, 9,  'BC-0025', 'AVAILABLE',   'Floor 3 / Biz / Shelf 04',  'Good'),
    (26, 9,  'BC-0026', 'AVAILABLE',   'Floor 3 / Biz / Shelf 04',  'Like New'),
    (27, 9,  'BC-0027', 'AVAILABLE',   'Floor 3 / Biz / Shelf 04',  'Good'),
    (28, 10, 'BC-0028', 'HELD',        'Floor 2 / Tech / Shelf 01', 'Good - Hold shelf'),
    (29, 10, 'BC-0029', 'HELD',        'Floor 2 / Tech / Shelf 01', 'Good - Hold shelf'),
    (30, 10, 'BC-0030', 'MAINTENANCE', 'Floor 2 / Tech / Shelf 01', 'Spine rebinding')
ON CONFLICT (id) DO NOTHING;

SELECT setval(pg_get_serial_sequence('authors', 'id'), COALESCE((SELECT MAX(id) FROM authors), 1));
SELECT setval(pg_get_serial_sequence('categories', 'id'), COALESCE((SELECT MAX(id) FROM categories), 1));
SELECT setval(pg_get_serial_sequence('books', 'id'), COALESCE((SELECT MAX(id) FROM books), 1));
SELECT setval(pg_get_serial_sequence('book_copies', 'id'), COALESCE((SELECT MAX(id) FROM book_copies), 1));
