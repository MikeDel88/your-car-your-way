INSERT INTO account (id, name, email) VALUES
    ('11111111-1111-1111-1111-111111111111', 'Jeanne Dupont', 'demo@ycyw.example'),
    ('22222222-2222-2222-2222-222222222222', 'Marc Durand', 'autre.client@ycyw.example'),
    ('33333333-3333-3333-3333-333333333333', 'Compte sans reservation', 'sans.reservation@ycyw.example')
ON CONFLICT (id) DO NOTHING;

INSERT INTO agency (id, name) VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'Agence Paris'),
    ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', 'Agence Lyon')
ON CONFLICT (id) DO NOTHING;

INSERT INTO agency_contact (agency_id, email, phone) VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'contact@agence-paris.ycyw.example', '+33 1 23 45 67 89'),
    ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', 'contact@agence-lyon.ycyw.example', '+33 4 12 34 56 78')
ON CONFLICT (agency_id) DO NOTHING;

INSERT INTO reservation (id, status, account_id, agency_id) VALUES
    ('RES-123', 'ongoing', '11111111-1111-1111-1111-111111111111', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'),
    ('RES-456', 'confirmed', '22222222-2222-2222-2222-222222222222', 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb')
ON CONFLICT (id) DO NOTHING;
