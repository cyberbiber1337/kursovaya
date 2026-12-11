"""Run against a fresh demo database. Creates test records."""
import concurrent.futures
import datetime as dt
import http.cookiejar
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE = sys.argv[1] if len(sys.argv) > 1 else 'http://127.0.0.1:8080'
DEMO_PASSWORD = 'SpaDemo2026!'
SUFFIX = uuid.uuid4().hex[:8]


class Session:
    def __init__(self):
        self.http = urllib.request.build_opener(
            urllib.request.ProxyHandler({}), urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar())
        )

    def call(self, method, path, body=None, expected=200, token=True):
        headers = {}
        if method != 'GET' and token:
            csrf = self.call('GET', '/csrf')
            headers[csrf['headerName']] = csrf['token']
        data = None
        if isinstance(body, dict):
            headers['Content-Type'] = 'application/json'
            data = json.dumps(body).encode()
        elif body is not None:
            headers['Content-Type'] = 'application/x-www-form-urlencoded'
            data = body
        request = urllib.request.Request(BASE + '/api' + path, data=data, method=method, headers=headers)
        try:
            response = self.http.open(request, timeout=15)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            payload = response.read()
            assert response.code == expected, (method, path, response.code, expected, payload)
            return json.loads(payload) if payload else None

    def login(self, email, password=DEMO_PASSWORD, expected=204):
        body = urllib.parse.urlencode(dict(username=email, password=password)).encode()
        self.call('POST', '/login', body, expected)


def registration(email, name='Тестовый пользователь'):
    return {'email': email, 'password': DEMO_PASSWORD, 'fullName': name, 'phone': '+7 900 000-10-10'}


def main():
    visitor = Session()
    visitor.call('GET', '/orders', expected=401)
    visitor.call('POST', '/register', registration('bad@spa.test'), expected=403, token=False)
    visitor.login('client@spa.test', 'wrongpass', expected=401)
    email = f'client-{SUFFIX}@spa.test'
    visitor.call('POST', '/register', registration(email), expected=201)
    visitor.call('POST', '/register', registration(email.upper()), expected=409)
    visitor.login(email)
    assert visitor.call('GET', '/me')['role'] == 'CLIENT'
    print('01 OK: вход, регистрация, дубликат почты, гость и CSRF')

    manager = Session()
    manager.login('manager@spa.test')
    manager_alt = Session()
    manager_alt.login('manager@spa.test')
    master = Session()
    master.login('master@spa.test')
    other_client = Session()
    other_client.login('client@spa.test')
    assert master.call('GET', '/me')['role'] == 'MASTER'
    visitor.call('GET', '/accounts', expected=403)
    master.call('POST', '/orders', {'procedureIds': [1]}, expected=403)
    print('02 OK: серверное разграничение ролей')

    procedure = {'name': 'Пробный массаж ' + SUFFIX, 'category': 'Массаж',
                 'description': 'Услуга для проверки', 'price': 750, 'durationMinutes': 30}
    manager.call('POST', '/procedures', {**procedure, 'price': -1}, expected=400)
    new_procedure = manager.call('POST', '/procedures', procedure, expected=201)
    proc_id = new_procedure['id']
    another = [item for item in visitor.call('GET', '/procedures') if item['id'] != proc_id][0]
    visitor.call('POST', '/orders', {'procedureIds': []}, expected=400)
    visitor.call('POST', '/orders', {'procedureIds': [9223372036854775807]}, expected=404)
    order = visitor.call('POST', '/orders', {'procedureIds': [proc_id, another['id']],
                         'comment': '<b>Дополнительная процедура</b>'}, expected=201)
    assert order['price'] == 750 + another['price'] and len(order['items']) == 2
    assert order['durationMinutes'] == 30 + another['durationMinutes']
    changed = manager.call('PUT', f'/procedures/{proc_id}', {**procedure, 'price': 900})
    assert changed['price'] == 900
    manager.call('DELETE', f'/procedures/{proc_id}', expected=204)
    assert visitor.call('GET', '/orders')[0]['items'][0]['price'] == 750
    assert not any(row['id'] == order['id'] for row in other_client.call('GET', '/orders'))
    print('03 OK: CRUD, валидация, снимок услуги и доступ клиента к своим заказам')

    master_id = master.call('GET', '/me')['id']
    manager.call('PUT', f'/accounts/{master_id}', {
        'fullName': 'Елена Соколова', 'phone': '+7 900 000-01-02', 'capacity': 2, 'specialty': 'Массаж'
    })
    order2 = visitor.call('POST', '/orders', {'procedureIds': [another['id']]}, expected=201)
    order3 = visitor.call('POST', '/orders', {'procedureIds': [another['id']]}, expected=201)
    future = dt.datetime.now(dt.timezone.utc) + dt.timedelta(days=2)
    decision = {'status': 'CONFIRMED', 'masterId': master_id, 'price': 2800,
                'durationMinutes': 70, 'scheduledAt': future.isoformat()}
    manager.call('PATCH', f"/orders/{order['id']}", {**decision, 'scheduledAt': '2020-01-01T10:00:00Z'}, expected=400)
    # Сначала займём один слот и проверим пересечение с ещё доступной вместимостью.
    manager.call('PATCH', f"/orders/{order['id']}", decision)
    overlap = manager.call('PATCH', f"/orders/{order2['id']}", decision, expected=409)
    assert 'занят' in overlap['detail']
    decision2 = {**decision, 'scheduledAt': (future + dt.timedelta(hours=3)).isoformat()}

    # Два независимых сеанса конкурируют за последнее место мастера.
    def try_confirm(session, row, start_offset):
        appointment = (future + dt.timedelta(hours=start_offset)).isoformat()
        try:
            return session.call('PATCH', f"/orders/{row['id']}", {**decision2, 'scheduledAt': appointment})['status']
        except AssertionError as error:
            assert error.args[0][2] == 409, error
            return 'REJECTED'

    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        results = [pool.submit(try_confirm, manager, order2, 3), pool.submit(try_confirm, manager_alt, order3, 5)]
        assert sorted(job.result() for job in results) == ['CONFIRMED', 'REJECTED']
    assert master.call('GET', '/me')['available'] == 0
    assert any(row['id'] == order['id'] for row in master.call('GET', '/orders'))
    manager.call('DELETE', f'/accounts/{master_id}', expected=409)
    print('04 OK: назначение, пересечение времени, конкурентное назначение, лимит и кабинет мастера')

    path = f"/orders/{order['id']}"
    manager.call('PATCH', path, {'status': 'COMPLETED'}, expected=409)
    manager.call('PATCH', path, {'status': 'IN_PROGRESS'})
    manager.call('PATCH', path, {'status': 'COMPLETED'})
    assert master.call('GET', '/me')['available'] == 1
    stats = manager.call('GET', '/stats')
    assert stats['users'] >= 4 and stats['totalOrders'] >= 3 and stats['averageConfirmationMinutes'] is not None
    print('05 OK: переходы статусов, освобождение лимита и статистика')

    employee = manager.call('POST', '/accounts',
                            {'credentials': registration(f'master-{SUFFIX}@spa.test'),
                             'role': 'MASTER', 'specialty': 'Массаж', 'capacity': 1}, expected=201)
    manager.call('DELETE', f"/accounts/{employee['id']}", expected=204)
    Session().login(employee['email'], expected=401)
    manager.call('PUT', f"/accounts/{visitor.call('GET', '/me')['id']}",
                 {'fullName': 'Клиент после редактирования', 'phone': '+7 900 000-20-20'})
    assert visitor.call('GET', '/me')['fullName'] == 'Клиент после редактирования'
    manager.call('POST', '/accounts', {'credentials': registration(f'manager-{SUFFIX}@spa.test'),
                 'role': 'MANAGER'}, expected=201)
    visitor.call('POST', '/logout', expected=204)
    visitor.call('GET', '/me', expected=401)
    print('06 OK: создание сотрудников, изменение клиента, отключение мастера и выход')


if __name__ == '__main__':
    main()
