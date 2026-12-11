-- 빈 DB에서 수동 실행용 개발 테스트 계정. 애플리케이션이 자동 실행하지 않음
-- schema.sql로 테이블을 만든 뒤 실행한다. 운영 DB에는 넣지 않는다.
-- 비밀번호는 3개 모두 개발용 비밀번호 test1234를 BCrypt(비용 10)로 암호화한 값이다. 평문은 저장하지 않는다.
-- 같은 비밀번호라도 salt가 달라 해시는 모두 다르다.

INSERT INTO employee (emp_no, emp_nm, password, role, create_emp_no) VALUES
  ('900020', '관리자',     '$2a$10$0/PfC6kxRy9sfGlxkQ6sIebg3BP74ZnZpqsSqfQ8UJxVxYKV.SiuW', 'ADMIN', 'SYSTEM'),
  ('900021', '인사담당자', '$2a$10$aO3RGRWbbtLyADj0V9TO4OzeBO/G/xywrU4xd6mp3tWYpsjVWEikK', 'HR',    'SYSTEM'),
  ('900022', '일반사용자', '$2a$10$uKaQcLbO4zIn7BCX.DqA4u/AadocOd3rASrKvSxuw/IHyM5B3b/MK', 'USER',  'SYSTEM');
