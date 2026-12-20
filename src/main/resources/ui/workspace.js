const byId = id => document.getElementById(id);
const role = byId('role');
const detail = byId('detail');
const dialog = byId('form-dialog');
const editor = byId('editor');
const search = byId('search');
const notice = byId('notice');

const statuses = {
  open: 'Открыта',
  closed: 'Закрыта',
  proposed: 'Предложена',
  accepted: 'Принята',
  rejected: 'Отклонена',
  offer_confirmed: 'Офер подтверждён',
  started: 'Выход на работу',
};

const companies = { 1: 'Альфа', 2: 'Бета' };
const number = new Intl.NumberFormat('ru', { maximumSignificantDigits: 21 });
const date = new Intl.DateTimeFormat('ru', { dateStyle: 'medium', timeStyle: 'short' });
let vacancies = [];
let counts = new Map();
let selected;
let view = 'applications';
let rosterRequest = 0;
let detailRequest = 0;
let writing = false;
let formAction;

function element(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(attrs)) node.setAttribute(key, value);
  node.append(...children);
  return node;
}

function button(label, action, attrs = {}) {
  const node = element('button', { type: 'button', ...attrs }, label);
  node.addEventListener('click', action);
  return node;
}

function paragraph(text, className = 'empty') {
  return element('p', { class: className }, text);
}

function announce(message, error = false) {
  notice.className = error ? 'error' : '';
  notice.textContent = message;
}

async function api(path, { method = 'GET', body, as = role.value, raw = false } = {}) {
  const headers = { 'X-Role': as === 'recruiter' ? 'recruiter' : 'company' };
  if (as !== 'recruiter') headers['X-Company-Id'] = as;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  let response;
  try {
    response = await fetch(path, { method, headers, body: JSON.stringify(body) });
  } catch {
    throw new Error('Связь с сервером потеряна. Проверьте, что Bridge360 запущен.');
  }
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    throw new Error(error.error || `Сервер ответил с ошибкой HTTP ${response.status}.`);
  }
  return raw ? response : response.json();
}

function vacancyPath(vacancy = selected) {
  return `/vacancies/${vacancy.vacancy_id}`;
}

function applicationPath(row) {
  return `/applications/${row.application_id}`;
}

function stateLabel(status) {
  return element('span', { class: 'state', 'data-state': status }, statuses[status] ?? status);
}

function renderSummary(summary) {
  const values = [
    ['Открыты', summary.vacancies.open],
    ['Закрыты', summary.vacancies.closed],
    ['Предложено', summary.applications.proposed],
    ['Принято', summary.applications.accepted],
    ['Отклонено', summary.applications.rejected],
    ['Оферы', summary.applications.offer_confirmed],
    ['Выходы', summary.applications.started],
  ];
  byId('summary').replaceChildren(...values.map(([label, value]) =>
    element('div', {}, element('dt', {}, label), element('dd', {}, number.format(value)))));
}

function renderVacancies() {
  const term = search.value.trim().toLocaleLowerCase('ru');
  const visible = vacancies.filter(vacancy =>
    `${vacancy.title} ${vacancy.specialization}`.toLocaleLowerCase('ru').includes(term));
  byId('vacancy-count').textContent = visible.length === vacancies.length
    ? vacancies.length : `${visible.length} из ${vacancies.length}`;
  const rows = visible.map(vacancy => button('', () => {
    selected = vacancy;
    view = 'applications';
    renderVacancies();
    byId('vacancies').querySelector('[aria-current="true"]')?.focus();
    loadDetail();
  }, { class: 'vacancy', 'aria-current': String(selected?.vacancy_id === vacancy.vacancy_id) }));
  rows.forEach((row, index) => {
    const vacancy = visible[index];
    const company = companies[vacancy.company_id] ?? `Компания №${vacancy.company_id}`;
    row.append(element('strong', {}, vacancy.title),
      element('span', { class: 'vacancy-meta' },
        stateLabel(vacancy.status),
        element('span', {}, company),
        element('span', {}, `Кандидатур: ${counts.get(vacancy.vacancy_id) ?? 0}`)));
  });
  byId('vacancies').replaceChildren(...(rows.length ? rows : [
    paragraph(term ? 'По этому запросу ничего не найдено.' : 'Вакансий пока нет.'),
  ]));
}

async function loadRoster() {
  const request = ++rosterRequest;
  ++detailRequest;
  const as = role.value;
  const create = byId('create');
  create.disabled = true;
  create.textContent = as === 'recruiter' ? 'Добавить кандидата' : 'Создать вакансию';
  detail.setAttribute('aria-busy', 'true');
  detail.replaceChildren(paragraph('Загрузка реестра…'));
  try {
    const [list, summary, tally] = await Promise.all([
      api('/vacancies', { as }), api('/analytics', { as }), api('/analytics/vacancies', { as }),
    ]);
    if (request !== rosterRequest) return;
    vacancies = list.sort((first, second) =>
      Number(second.status === 'open') - Number(first.status === 'open'));
    counts = new Map(tally.map(row => [row.vacancy_id, row.applications]));
    selected = vacancies.find(vacancy => vacancy.vacancy_id === selected?.vacancy_id) ?? vacancies[0];
    renderSummary(summary);
    renderVacancies();
    create.disabled = false;
    await loadDetail();
  } catch (error) {
    if (request !== rosterRequest) return;
    detail.setAttribute('aria-busy', 'false');
    detail.replaceChildren(paragraph(error.message, 'error'), button('Повторить загрузку', loadRoster));
  }
}

async function loadDetail() {
  const request = ++detailRequest;
  const vacancy = selected;
  const as = role.value;
  const activeView = view;
  detail.setAttribute('aria-busy', 'false');
  if (!vacancy) {
    detail.replaceChildren(element('h2', {}, 'Реестр пока пуст'),
      paragraph(as === 'recruiter'
        ? 'Переключитесь на роль компании, чтобы создать первую вакансию.'
        : 'Создайте вакансию, чтобы рекрутер мог предложить кандидатов.'));
    return;
  }
  const path = vacancyPath(vacancy);
  const canMatch = as === 'recruiter' && vacancy.status === 'open';
  if (!canMatch) view = 'applications';
  const heading = element('h2', { tabindex: '-1' }, vacancy.title);
  const actions = element('div', { class: 'actions' },
    stateLabel(vacancy.status),
    button('Скачать CSV', () => downloadCsv(vacancy, as)));
  const panel = element('div', { class: 'panel', id: 'vacancy-panel' }, paragraph('Загрузка…'));
  const tabs = element('nav', { class: 'tabs', 'aria-label': 'Разделы вакансии' });
  for (const [key, label] of [['applications', 'Кандидатуры'], ['matches', 'Подбор']]) {
    if (key === 'matches' && !canMatch) continue;
    const tab = button(label, () => {
      if (view === key) return;
      view = key;
      loadDetail();
      detail.querySelector('[aria-pressed="true"]')?.focus();
    }, { 'aria-pressed': String(view === key), 'aria-controls': 'vacancy-panel' });
    tabs.append(tab);
  }
  const metadata = characteristics([
    ['Номер вакансии', `№${vacancy.vacancy_id}`],
    ['Специализация', vacancy.specialization],
    ['Минимальный опыт', `${number.format(vacancy.min_experience_years)} г.`],
    ['Бюджет', `до ${number.format(vacancy.salary_budget_max)} у. е. / мес.`],
  ]);
  detail.replaceChildren(element('div', { class: 'detail-heading' }, heading, actions),
    metadata, tabs, panel);
  panel.setAttribute('aria-busy', 'true');

  try {
    const rows = await api(path + '/applications', { as });
    if (request !== detailRequest) return;
    if (canMatch && rows.some(row => row.status === 'started')) {
      actions.append(button('Закрыть вакансию', () =>
        openForm('Закрыть вакансию', 'Подтвердить', [], data =>
          submitChange(path + '/close', data, 'Вакансия закрыта.'), 'Новые предложения и решения будут недоступны.')));
    }
    if (activeView === 'matches' && canMatch) {
      await renderMatches(panel, path, rows, as, request);
    } else {
      panel.replaceChildren(rows.length
        ? element('ul', { class: 'rows' }, ...rows.map(row => applicationRow(row, vacancy, as)))
        : paragraph(canMatch ? 'Кандидатур пока нет. Откройте «Подбор», чтобы предложить кандидата.'
          : 'По этой вакансии пока нет кандидатур.'));
    }
  } catch (error) {
    if (request === detailRequest) {
      panel.replaceChildren(paragraph(error.message, 'error'), button('Повторить загрузку', loadDetail));
    }
  } finally {
    panel.setAttribute('aria-busy', 'false');
  }
}

function applicationRow(row, vacancy, as) {
  const candidate = row.candidate;
  const path = applicationPath(row);
  const actions = element('div', { class: 'actions' });
  if (vacancy.status === 'open' && as !== 'recruiter') {
    if (row.status === 'proposed') {
      actions.append(
        button('Принять', () => submitChange(path + '/accept', {}, 'Кандидатура принята.'), { class: 'primary' }),
        button('Отклонить', () => openForm('Отклонить кандидатуру', 'Отклонить',
          [['reason', 'Причина отказа', 'textarea']], data =>
            submitChange(path + '/reject', data, 'Кандидатура отклонена.'))));
    }
    if (row.status === 'accepted') actions.append(button('Подтвердить офер', () =>
      submitChange(path + '/confirm-offer', {}, 'Офер подтверждён.'), { class: 'primary' }));
  }
  if (vacancy.status === 'open' && as === 'recruiter' && row.status === 'offer_confirmed') {
    actions.append(button('Отметить выход', () => submitChange(path + '/start', {}, 'Выход на работу отмечен.'),
      { class: 'primary' }));
  }
  const item = element('li', {},
    element('div', { class: 'section-heading' }, element('h3', {}, candidate.name), stateLabel(row.status)),
    candidateMetadata(candidate));
  if (actions.childElementCount) item.append(actions);
  item.append(expandable('История решений', async () => renderHistory(await api(path + '/history', { as }))));
  if (as === 'recruiter' && ['offer_confirmed', 'started'].includes(row.status)) {
    item.append(expandable('Чек-лист релокации', async () =>
      renderChecklist(await api(path + '/checklist', { as }), path)));
  }
  return item;
}

function candidateMetadata(candidate, { showId = true } = {}) {
  return characteristics([
    ...(showId ? [['Номер кандидата', `№${candidate.candidate_id}`]] : []),
    ['Специализация', candidate.specialization],
    ['Опыт', `${number.format(candidate.experience_years)} г.`],
    ['Зарплатные ожидания', `${number.format(candidate.salary_expectation)} у. е. / мес.`],
  ]);
}

function characteristics(fields) {
  return element('dl', { class: 'characteristics' }, ...fields.map(([label, value]) =>
    element('div', {}, element('dt', {}, label), element('dd', {}, value))));
}

function expandable(label, read) {
  const body = element('div');
  const box = element('details', {}, element('summary', {}, label), body);
  let loading = false;
  let loaded = false;
  async function load() {
    if (loading || loaded) return;
    loading = true;
    body.replaceChildren(paragraph('Загрузка…'));
    try {
      body.replaceChildren(await read());
      loaded = true;
    } catch (error) {
      body.replaceChildren(paragraph(error.message, 'error'), button('Повторить', load));
    } finally {
      loading = false;
    }
  }
  box.addEventListener('toggle', () => {
    if (box.open) load();
  });
  return box;
}

function renderHistory(history) {
  return element('ol', { class: 'history' }, ...history.map(event => {
    const previous = event.from_status ? `${statuses[event.from_status]} → ` : '';
    const actor = event.actor_role === 'recruiter' ? 'Рекрутер' : 'Компания';
    return element('li', {}, `${previous}${statuses[event.to_status]} · ${actor} · `,
      element('time', { datetime: event.changed_at }, date.format(new Date(event.changed_at))),
      event.reason ? paragraph(event.reason, 'meta') : '');
  }));
}

function renderChecklist(items, path) {
  const list = element('ul', { class: 'checklist' });
  function draw(entries) {
    list.replaceChildren(...entries.map(item => element('li', {},
      paragraph(item.item_name, 'meta'),
      item.completed ? element('span', { class: 'state' }, 'Выполнено') :
        button('Отметить выполненным', async () => {
          await submitChange(path + '/checklist', { item_name: item.item_name }, 'Пункт отмечен.', {
            method: 'PATCH', onSuccess: draw,
          });
          list.closest('details')?.querySelector('summary').focus();
        }, { 'aria-label': `Отметить выполненным: ${item.item_name}` }))));
  }
  draw(items);
  return list;
}

async function renderMatches(panel, path, applications, as, request) {
  const scores = await api(path + '/matches', { as });
  if (request !== detailRequest) return;
  const proposed = new Map(applications.map(row => [row.candidate.candidate_id, row.candidate]));
  const candidates = await Promise.all(scores.map(({ candidate_id: id }) =>
    proposed.get(id) ?? api(`/candidates/${id}`, { as })));
  if (request !== detailRequest) return;
  const offer = data => submitChange(path + '/applications', data, 'Кандидатура предложена.');
  const rows = scores.map((score, index) => {
    const candidate = candidates[index];
    const criteria = element('ul', { class: 'criteria' },
      ...['specialization', 'experience', 'salary'].map(key => element('li', {}, score[key].explanation)));
    const details = element('details', {}, element('summary', {}, 'Как получена оценка'), criteria);
    return element('li', {}, element('div', { class: 'section-heading' }, element('h3', {}, candidate.name),
      element('span', { class: 'state' }, `${score.score} из 3`)),
      candidateMetadata(candidate, { showId: false }), details,
      element('div', { class: 'actions' }, proposed.has(candidate.candidate_id)
        ? element('span', { class: 'muted' }, 'Уже в кандидатурах')
        : button('Предложить', () => offer({ candidate_id: candidate.candidate_id }))));
  });
  panel.replaceChildren(element('div', { class: 'section-heading' },
    element('h3', {}, 'Рейтинг кандидатов'),
    button('Предложить по ID', () => openForm('Предложить кандидата', 'Предложить',
      [['candidate_id', 'ID кандидата', 'number', '1', '1']], offer))),
    rows.length ? element('ul', { class: 'rows' }, ...rows)
      : paragraph('Добавьте карточку кандидата, чтобы увидеть оценку соответствия.'));
}

async function downloadCsv(vacancy, as) {
  try {
    const response = await api(vacancyPath(vacancy) + '/applications.csv', { as, raw: true });
    const url = URL.createObjectURL(await response.blob());
    const link = element('a', { href: url, download: `vacancy-${vacancy.vacancy_id}-applications.csv` });
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  } catch (error) {
    announce(error.message, true);
  }
}

function openForm(title, label, fields, action, description) {
  byId('form-title').textContent = title;
  byId('save').textContent = label;
  byId('form-error').hidden = true;
  formAction = action;
  const inputs = fields.map(([name, caption, type, min, step]) => {
    const attrs = { name, required: '' };
    const input = type === 'textarea' ? element('textarea', { ...attrs, rows: '3' }) :
      element('input', { ...attrs, type, ...(min === undefined ? {} : { min, step }) });
    return element('label', {}, caption, input);
  });
  byId('fields').replaceChildren(...inputs, ...(description ? [paragraph(description, 'meta')] : []));
  dialog.showModal();
}

async function submitChange(path, body, message, { method = 'POST', onSuccess } = {}) {
  if (writing) return false;
  writing = true;
  role.disabled = true;
  byId('create').disabled = true;
  byId('save').disabled = true;
  byId('cancel').disabled = true;
  const workspace = document.querySelector('.workspace');
  workspace.inert = true;
  try {
    const result = await api(path, { method, body });
    if (onSuccess) onSuccess(result);
    else {
      if (path === '/vacancies') selected = result;
      if (dialog.open) dialog.close();
      await loadRoster();
    }
    announce(typeof message === 'function' ? message(result) : message);
    return true;
  } catch (error) {
    if (dialog.open) throw error;
    announce(error.message, true);
    return false;
  } finally {
    writing = false;
    workspace.inert = false;
    if (!dialog.open && !onSuccess) detail.querySelector('h2[tabindex]')?.focus();
    role.disabled = false;
    byId('create').disabled = false;
    byId('save').disabled = false;
    byId('cancel').disabled = false;
  }
}

byId('create').addEventListener('click', () => {
  const candidate = role.value === 'recruiter';
  openForm(candidate ? 'Добавить кандидата' : 'Создать вакансию', 'Сохранить', [
    [candidate ? 'name' : 'title', candidate ? 'Имя кандидата' : 'Название вакансии', 'text'],
    ['specialization', 'Специализация', 'text'],
    [candidate ? 'experience_years' : 'min_experience_years', candidate ? 'Опыт, лет' : 'Минимальный опыт, лет', 'number', '0', '1'],
    [candidate ? 'salary_expectation' : 'salary_budget_max',
      candidate ? 'Зарплатные ожидания, у. е. / мес.' : 'Бюджет до, у. е. / мес.', 'number', '0', 'any'],
  ], data => submitChange(candidate ? '/candidates' : '/vacancies', data,
    candidate ? created => `Карточка «${created.name}» добавлена, ID ${created.candidate_id}.` : 'Вакансия создана.'));
});

byId('cancel').addEventListener('click', () => dialog.close());
dialog.addEventListener('cancel', event => {
  if (writing) event.preventDefault();
});
editor.addEventListener('submit', async event => {
  event.preventDefault();
  const errorBox = byId('form-error');
  errorBox.hidden = true;
  const data = {};
  for (const field of editor.querySelectorAll('input, textarea')) {
    if (!field.value.trim() || (field.type === 'number' && !Number.isFinite(Number(field.value)))) {
      errorBox.textContent = 'Заполните поле допустимым значением.';
      errorBox.hidden = false;
      field.focus();
      return;
    }
    data[field.name] = field.type === 'number' ? Number(field.value) : field.value.trim();
  }
  try {
    await formAction(data);
  } catch (error) {
    errorBox.textContent = error.message;
    errorBox.hidden = false;
  }
});

role.addEventListener('change', () => {
  selected = undefined;
  vacancies = [];
  counts = new Map();
  view = 'applications';
  search.value = '';
  byId('vacancies').replaceChildren();
  byId('vacancy-count').textContent = '';
  byId('summary').replaceChildren();
  announce('');
  loadRoster();
});
search.addEventListener('input', renderVacancies);
loadRoster();
