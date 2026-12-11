'use strict';

const workspace = document.querySelector('#workspace');
const nav = document.querySelector('#nav');
const notice = document.querySelector('#notice');
const roles = { CLIENT: 'Клиент', MANAGER: 'Менеджер', MASTER: 'Мастер' };
const statuses = {
  NEW: 'Новый', CONFIRMED: 'Подтверждён', IN_PROGRESS: 'В работе',
  COMPLETED: 'Завершён', CANCELLED: 'Отменён'
};
const nextStatuses = {
  NEW: ['CONFIRMED', 'CANCELLED'],
  CONFIRMED: ['CONFIRMED', 'IN_PROGRESS', 'CANCELLED'],
  IN_PROGRESS: ['COMPLETED', 'CANCELLED']
};
const rubles = new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB' });
const dates = new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' });
let user = null;
let csrf;

function node(tag, value, className) {
  const item = document.createElement(tag);
  if (value != null) item.textContent = value;
  if (className) item.className = className;
  return item;
}

function announce(message = '', error = false, target = notice) {
  target.hidden = !message;
  target.classList.toggle('error', error);
  target.textContent = message;
}

async function request(path, method = 'GET', body) {
  const headers = {};
  if (method !== 'GET') {
    csrf ??= await request('/csrf');
    headers[csrf.headerName] = csrf.token;
  }
  if (body && !(body instanceof URLSearchParams)) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(body);
  }
  const response = await fetch('/api' + path, { method, headers, body });
  if (!response.ok) {
    const data = await response.json().catch(() => ({}));
    const fallback = {
      400: 'Проверьте введённые данные.', 401: 'Проверьте почту и пароль или войдите снова.',
      403: 'Действие недоступно. Если сеанс истёк, обновите страницу и войдите снова.',
      404: 'Запись не найдена.', 409: 'Запись конфликтует с текущими данными.'
    };
    throw new Error(data.detail || fallback[response.status] || 'Сервер не смог выполнить запрос.');
  }
  return response.status === 204 ? undefined : response.json();
}

function button(text, action, secondary = false) {
  const item = node('button', text, secondary ? 'secondary' : '');
  item.type = 'button';
  item.addEventListener('click', async () => {
    item.disabled = true;
    try { await action(); }
    catch (error) { announce(error.message, true); }
    finally { item.disabled = false; }
  });
  return item;
}

function input(name, label, options = {}) {
  const wrapper = node('label', label);
  const control = node(options.tag || 'input');
  for (const [key, value] of Object.entries(options)) {
    if (key !== 'tag') control[key] = value;
  }
  control.name = name;
  wrapper.append(control);
  return wrapper;
}

function select(name, label, choices, selected = '') {
  const wrapper = node('label', label);
  const control = node('select');
  control.name = name;
  control.setAttribute('aria-label', label);
  for (const [value, text] of choices) {
    const option = node('option', text);
    option.value = value;
    control.append(option);
  }
  control.value = selected;
  wrapper.append(control);
  return wrapper;
}

function submit(form, label, handler, onError = notice) {
  const action = node('button', label);
  action.type = 'submit';
  form.append(action);
  form.addEventListener('submit', async event => {
    event.preventDefault();
    action.disabled = true;
    announce('', false, onError);
    try { await handler(Object.fromEntries(new FormData(form))); }
    catch (error) { announce(error.message, true, onError); }
    finally { action.disabled = false; }
  });
}

function dialog(title, fields, action, save) {
  const modal = node('dialog');
  const message = node('p');
  message.setAttribute('role', 'alert');
  message.hidden = true;
  const form = node('form', null, 'auth-form');
  form.append(...fields);
  submit(form, action, async data => {
    await save(data);
    modal.close();
  }, message);
  modal.append(node('h2', title), message, form, button('Закрыть', () => modal.close(), true));
  document.body.append(modal);
  modal.addEventListener('close', () => modal.remove(), { once: true });
  modal.showModal();
}

function auth(register = false) {
  workspace.replaceChildren();
  nav.querySelectorAll('button').forEach(item => item.remove());
  const panel = node('section', null, 'card narrow');
  const form = node('form', null, 'auth-form');
  if (register) form.append(
    input('fullName', 'ФИО', { required: true, maxLength: 120, autocomplete: 'name' }),
    input('phone', 'Телефон', { type: 'tel', required: true, maxLength: 30, autocomplete: 'tel' })
  );
  form.append(input('email', 'Почта', { type: 'email', required: true, maxLength: 254, autocomplete: 'username' }),
    input('password', 'Пароль', { type: 'password', required: true, minLength: register ? 8 : 1,
      maxLength: 72, autocomplete: register ? 'new-password' : 'current-password' }));
  submit(form, register ? 'Создать аккаунт' : 'Войти', async data => {
    if (register) {
      await request('/register', 'POST', data);
      auth();
      announce('Аккаунт создан. Войдите с указанной почтой и паролем.');
      return;
    }
    await request('/login', 'POST', new URLSearchParams({ username: data.email, password: data.password }));
    csrf = undefined;
    user = await request('/me');
    menu();
    await openPage(user.role === 'CLIENT' ? 'catalog' : 'orders');
  });
  panel.append(node('h1', register ? 'Регистрация' : 'Вход'), form,
    button(register ? 'У меня есть аккаунт' : 'Регистрация клиента', () => {
      announce();
      auth(!register);
    }, true));
  workspace.append(panel);
}

const pages = { catalog: 'Услуги', orders: 'Заказы', accounts: 'Пользователи', stats: 'Статистика' };

function menu() {
  const keys = user.role === 'MANAGER' ? Object.keys(pages) : user.role === 'MASTER' ? ['orders'] : ['catalog', 'orders'];
  for (const key of keys) {
    const item = button(pages[key], () => openPage(key));
    item.dataset.page = key;
    nav.insertBefore(item, nav.querySelector('a'));
  }
  nav.append(button('Выйти', async () => {
    await request('/logout', 'POST');
    csrf = undefined;
    user = null;
    announce();
    auth();
  }));
}

async function openPage(key, clearNotice = true) {
  if (clearNotice) announce();
  const panel = node('section', null, 'card');
  panel.append(node('h1', pages[key]));
  switch (key) {
    case 'catalog': await catalog(panel); break;
    case 'orders': await orders(panel); break;
    case 'accounts': await accounts(panel); break;
    case 'stats': await stats(panel); break;
  }
  workspace.replaceChildren(node('p', user.fullName + ' · ' + roles[user.role], 'small'), panel);
  for (const item of nav.querySelectorAll('[data-page]')) {
    item.setAttribute('aria-current', item.dataset.page === key ? 'page' : 'false');
  }
}

function searchable(panel, rows, columns, searchText, filters = [], sorters = []) {
  const toolbar = node('div', null, 'toolbar');
  const search = input('search', 'Поиск', { type: 'search' });
  const sort = select('sort', 'Сортировка', [['', 'По умолчанию'], ...sorters.map(([label], index) => [index, label])]);
  toolbar.append(search, ...filters.map(filter => filter[0]), sort);
  const wrap = node('div', null, 'table-wrap');
  const table = node('table');
  const head = table.createTHead().insertRow();
  for (const [label] of columns) {
    const cell = node('th', label);
    cell.scope = 'col';
    head.append(cell);
  }
  const body = table.createTBody();
  const empty = node('p', 'Записей нет.', 'small');
  function render() {
    const query = search.lastChild.value.trim().toLocaleLowerCase('ru');
    const visible = rows.filter(row => searchText(row).toLocaleLowerCase('ru').includes(query)
      && filters.every(([field, predicate]) => predicate(row, field.lastChild.value)));
    const criterion = sort.lastChild.value;
    if (criterion !== '') visible.sort(sorters[Number(criterion)][1]);
    body.replaceChildren();
    for (const row of visible) {
      const line = body.insertRow();
      for (const [, project] of columns) {
        const cell = line.insertCell();
        const value = project(row);
        if (value instanceof Node) cell.append(value);
        else cell.textContent = value ?? 'Нет данных';
      }
    }
    empty.hidden = visible.length > 0;
  }
  toolbar.addEventListener('input', render);
  wrap.append(table);
  panel.append(toolbar, wrap, empty);
  render();
}

async function catalog(panel) {
  const data = await request('/procedures');
  const selected = new Set();
  const staff = user.role === 'MANAGER';
  const actions = node('div', null, 'actions');
  const orderButton = button('Оформить заказ (0)', () => {
    if (!selected.size) throw new Error('Выберите хотя бы одну услугу.');
    dialog('Оформление заказа', [
      node('p', data.filter(item => selected.has(item.id)).map(item => item.name).join(', ')),
      input('comment', 'Пожелания или дополнительная услуга', { tag: 'textarea', maxLength: 1000 })
    ], 'Отправить заказ', async form => {
      const order = await request('/orders', 'POST', { procedureIds: [...selected], comment: form.comment });
      announce('Заказ № ' + order.id + ' отправлен.');
      await openPage('orders', false);
    });
  });
  actions.append(staff ? button('Добавить услугу', () => editProcedure()) : orderButton);
  panel.append(actions);
  const columns = [
    ['Услуга', item => item.name], ['Категория', item => item.category],
    ['Описание', item => item.description], ['Тариф', item => rubles.format(item.price)],
    ['Минуты', item => item.durationMinutes]
  ];
  columns.push(staff ? ['Действия', item => {
    const group = node('div', null, 'actions');
    group.append(button('Изменить', () => editProcedure(item), true),
      button('Удалить', () => confirmRemoval(item.name, '/procedures/' + item.id, 'catalog'), true));
    return group;
  }] : ['Выбор', item => {
    const checkbox = node('input');
    checkbox.type = 'checkbox';
    checkbox.checked = selected.has(item.id);
    checkbox.setAttribute('aria-label', 'Выбрать ' + item.name);
    checkbox.addEventListener('change', () => {
      if (checkbox.checked) selected.add(item.id);
      else selected.delete(item.id);
      orderButton.textContent = 'Оформить заказ (' + selected.size + ')';
    });
    return checkbox;
  }]);
  searchable(panel, data, columns, item => [item.name, item.category, item.description].join(' '),
    [], [['Название', (a, b) => a.name.localeCompare(b.name, 'ru')],
      ['Цена по возрастанию', (a, b) => a.price - b.price], ['Длительность', (a, b) => a.durationMinutes - b.durationMinutes]]);
}

function confirmRemoval(name, path, page) {
  dialog('Подтвердите удаление', [node('p', name)], 'Удалить', async () => {
    await request(path, 'DELETE');
    announce('Запись удалена из рабочего списка.');
    await openPage(page, false);
  });
}

function editProcedure(item = {}) {
  dialog(item.id ? 'Изменение услуги' : 'Новая услуга', [
    input('name', 'Название', { required: true, maxLength: 120, value: item.name ?? '' }),
    input('category', 'Категория', { required: true, maxLength: 80, value: item.category ?? '' }),
    input('description', 'Описание', { tag: 'textarea', required: true, maxLength: 1000, value: item.description ?? '' }),
    input('price', 'Цена, ₽', { type: 'number', min: 0, max: 99999999.99, step: '.01', required: true, value: item.price ?? '' }),
    input('durationMinutes', 'Длительность, мин', { type: 'number', min: 5, max: 720, required: true, value: item.durationMinutes ?? '' })
  ], 'Сохранить', async form => {
    await request('/procedures' + (item.id ? '/' + item.id : ''), item.id ? 'PUT' : 'POST',
      { ...form, price: Number(form.price), durationMinutes: Number(form.durationMinutes) });
    announce('Услуга сохранена.');
    await openPage('catalog', false);
  });
}

async function orders(panel) {
  const data = await request('/orders');
  let masters = [];
  if (user.role === 'MANAGER') masters = (await request('/accounts')).filter(item => item.role === 'MASTER' && item.active);
  if (user.role === 'MASTER') {
    user = await request('/me');
    panel.append(node('p', 'Активных заказов: ' + user.assigned + ' из ' + user.capacity + '. Доступно: ' + user.available + '.'));
  }
  const statusFilter = select('status', 'Статус', [['', 'Все'], ...Object.entries(statuses)]);
  const categories = [...new Set(data.flatMap(order => order.items.map(item => item.category)))].sort();
  const categoryFilter = select('category', 'Вид услуги', [['', 'Все'], ...categories.map(value => [value, value])]);
  const minPrice = input('minPrice', 'Цена от, ₽', { type: 'number', min: 0 });
  const maxPrice = input('maxPrice', 'Цена до, ₽', { type: 'number', min: 0 });
  const columns = [
    ['№', item => item.id], ['Услуги', item => item.items.map(entry => entry.name).join(', ')],
    ['Статус', item => statuses[item.status]], ['Стоимость', item => rubles.format(item.price)],
    ['Создан', item => dates.format(new Date(item.createdAt))],
    ['Запланирован', item => item.scheduledAt ? dates.format(new Date(item.scheduledAt)) : 'Ожидает назначения'],
    ['Мастер', item => item.masterName ?? 'Не назначен']
  ];
  if (user.role !== 'CLIENT') columns.splice(2, 0, ['Клиент', item => item.clientName]);
  columns.push(['Действия', item => {
    const actions = node('div', null, 'actions');
    actions.append(button('Открыть', () => orderDetail(item), true));
    if (user.role === 'MANAGER' && nextStatuses[item.status]) {
      actions.append(button('Обработать', () => processOrder(item, masters), true));
    }
    return actions;
  }]);
  searchable(panel, data, columns, item => [item.id, item.clientName, item.masterName, item.comment,
    ...item.items.map(entry => entry.name)].join(' '),
  [[statusFilter, (item, value) => !value || item.status === value],
    [categoryFilter, (item, value) => !value || item.items.some(entry => entry.category === value)],
    [minPrice, (item, value) => !value || item.price >= Number(value)],
    [maxPrice, (item, value) => !value || item.price <= Number(value)]],
  [['Сначала старые', (a, b) => Date.parse(a.createdAt) - Date.parse(b.createdAt)],
    ['Цена по возрастанию', (a, b) => a.price - b.price], ['Цена по убыванию', (a, b) => b.price - a.price]]);
}

function orderDetail(item) {
  const modal = node('dialog');
  const details = node('dl');
  const rows = [
    ['Статус', statuses[item.status]], ['Услуги', item.items.map(entry => entry.name).join(', ')],
    ['Стоимость', rubles.format(item.price)], ['Длительность', item.durationMinutes + ' мин'],
    ['Мастер', item.masterName ?? 'Не назначен'],
    ['Начало', item.scheduledAt ? dates.format(new Date(item.scheduledAt)) : 'Не назначено'],
    ['Комментарий', item.comment || 'Нет']
  ];
  if (user.role !== 'CLIENT') rows.push(['Клиент', item.clientName], ['Телефон', item.clientPhone]);
  for (const [title, value] of rows) details.append(node('dt', title), node('dd', value));
  modal.append(node('h2', 'Заказ № ' + item.id), details, button('Закрыть', () => modal.close(), true));
  document.body.append(modal);
  modal.addEventListener('close', () => modal.remove(), { once: true });
  modal.showModal();
}

function localDate(iso) {
  if (!iso) return '';
  const time = new Date(iso);
  return new Date(time.getTime() - time.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}

function processOrder(item, masters) {
  const stage = select('status', 'Новый статус', nextStatuses[item.status].map(value => [value, statuses[value]]),
    nextStatuses[item.status][0]);
  const details = node('div', null, 'fields');
  const master = select('masterId', 'Мастер', [['', 'Выберите мастера'],
    ...masters.map(person => [person.id, person.fullName + ' (' + person.specialty + ', свободно ' + person.available + ')'])],
  item.masterId ?? '');
  const price = input('price', 'Итоговая цена, ₽', { type: 'number', min: 0, step: '.01', value: item.price });
  const duration = input('durationMinutes', 'Длительность, мин', { type: 'number', min: 5, max: 14400, value: item.durationMinutes });
  const time = input('scheduledAt', 'Дата и время', { type: 'datetime-local', value: localDate(item.scheduledAt) });
  details.append(master, price, duration, time);
  function toggle() {
    const confirming = stage.lastChild.value === 'CONFIRMED';
    details.hidden = !confirming;
    for (const field of [master, price, duration, time]) field.lastChild.required = confirming;
  }
  stage.addEventListener('change', toggle);
  toggle();
  dialog('Обработка заказа № ' + item.id, [stage, details], 'Сохранить', async form => {
    const data = { status: form.status };
    if (form.status === 'CONFIRMED') Object.assign(data, {
      masterId: Number(form.masterId), price: Number(form.price), durationMinutes: Number(form.durationMinutes),
      scheduledAt: new Date(form.scheduledAt).toISOString()
    });
    await request('/orders/' + item.id, 'PATCH', data);
    announce('Заказ обновлён.');
    await openPage('orders', false);
  });
}

async function accounts(panel) {
  const data = await request('/accounts');
  panel.append(button('Добавить сотрудника', () => accountForm(), true));
  const roleFilter = select('role', 'Роль', [['', 'Все'], ...Object.entries(roles)]);
  searchable(panel, data, [
    ['ФИО', item => item.fullName], ['Почта', item => item.email], ['Телефон', item => item.phone],
    ['Роль', item => roles[item.role]], ['Специализация', item => item.specialty ?? ''],
    ['Загрузка', item => item.role === 'MASTER' ? item.assigned + ' / ' + item.capacity : ''],
    ['Статус', item => item.active ? 'Активен' : 'Отключён'],
    ['Действия', item => {
      const group = node('div', null, 'actions');
      if (item.active) group.append(button('Изменить', () => accountForm(item), true));
      if (item.active && item.role === 'MASTER') group.append(button('Удалить', () =>
        confirmRemoval(item.fullName, '/accounts/' + item.id, 'accounts'), true));
      return group;
    }]
  ], item => [item.fullName, item.email, item.phone, item.specialty].join(' '),
  [[roleFilter, (item, value) => !value || item.role === value]],
  [['По имени', (a, b) => a.fullName.localeCompare(b.fullName, 'ru')], ['По загрузке', (a, b) => b.assigned - a.assigned]]);
}

function accountForm(item = {}) {
  const fields = [
    input('fullName', 'ФИО', { value: item.fullName ?? '', required: true, maxLength: 120 }),
    input('phone', 'Телефон', { type: 'tel', value: item.phone ?? '', required: true, maxLength: 30 })
  ];
  const role = select('role', 'Роль', [['MASTER', roles.MASTER], ['MANAGER', roles.MANAGER]], 'MASTER');
  if (!item.id) fields.push(input('email', 'Почта', { type: 'email', required: true, maxLength: 254 }),
    input('password', 'Пароль', { type: 'password', required: true, minLength: 8, maxLength: 72 }), role);
  const masterFields = node('div', null, 'fields');
  const specialty = input('specialty', 'Специализация', { value: item.specialty ?? '', maxLength: 120 });
  const capacity = input('capacity', 'Лимит активных заказов', { type: 'number', min: 1, max: 100, value: item.capacity || 2 });
  masterFields.append(specialty, capacity);
  function toggle() {
    const isMaster = (item.role ?? role.lastChild.value) === 'MASTER';
    masterFields.hidden = !isMaster;
    specialty.lastChild.required = isMaster;
    capacity.lastChild.required = isMaster;
  }
  role.addEventListener('change', toggle);
  toggle();
  fields.push(masterFields);
  dialog(item.id ? 'Изменение данных' : 'Новый сотрудник', fields, 'Сохранить', async form => {
    const masterData = masterFields.hidden ? {} : { specialty: form.specialty, capacity: Number(form.capacity) };
    const contact = { fullName: form.fullName, phone: form.phone };
    if (item.id) await request('/accounts/' + item.id, 'PUT', { ...contact, ...masterData });
    else await request('/accounts', 'POST', {
      credentials: { ...contact, email: form.email, password: form.password }, role: form.role, ...masterData
    });
    announce('Данные пользователя сохранены.');
    await openPage('accounts', false);
  });
}

async function stats(panel) {
  const data = await request('/stats');
  const metrics = node('div', null, 'metrics');
  const pairs = [
    ['Активных пользователей', data.users], ['Всего заказов', data.totalOrders],
    ['Среднее время подтверждения', data.averageConfirmationMinutes == null ? 'Нет данных' : data.averageConfirmationMinutes + ' мин']
  ];
  for (const [label, value] of pairs) {
    const card = node('div', null, 'card');
    card.append(node('strong', value), node('span', label));
    metrics.append(card);
  }
  panel.append(metrics);
}

async function start() {
  const response = await fetch('/api/me');
  if (response.status === 401 || response.status === 403) {
    auth();
    return;
  }
  if (!response.ok) throw new Error('Не удалось загрузить приложение.');
  user = await response.json();
  menu();
  await openPage(user.role === 'CLIENT' ? 'catalog' : 'orders');
}
start().catch(error => announce(error.message, true));
