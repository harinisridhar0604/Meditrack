const list = document.getElementById('list');
const search = document.getElementById('search');
const message = document.getElementById('message');
const form = document.getElementById('addForm');
let equipment = [];

async function load() {
  try {
    const res = await fetch('/api/equipment');
    equipment = await res.json();
    render();
  } catch {
    message.textContent = 'Cannot reach the server. Start MediTrackServer and refresh.';
  }
}

async function post(url, data) {
  const res = await fetch(url, { method: 'POST', body: new URLSearchParams(data) });
  message.textContent = await res.text();
  if (res.ok) await load();
  return res.ok;
}

function element(tag, text) {
  const el = document.createElement(tag);
  el.textContent = text;
  return el;
}

function render() {
  const term = search.value.toLowerCase();
  const shown = equipment.filter(e => (e.name + ' ' + e.dept).toLowerCase().includes(term));
  list.replaceChildren(...shown.map(card));
  if (!shown.length) list.append(element('p', 'No equipment found.'));
}

function card(e) {
  const li = element('li', '');
  li.className = e.status === 'Overdue' ? 'over' : e.status === 'Due soon' ? 'due' : '';
  const due = e.daysLeft < 0 ? `${-e.daysLeft} days overdue` : `due in ${e.daysLeft} days`;
  const actions = element('div', '');
  actions.className = 'actions';

  const buttons = [];
  if (e.state === 'Working') buttons.push(['Report breakdown', 'complaint']);
  if (e.state === 'Open') buttons.push(['Start repair', 'progress']);
  if (e.state !== 'Working') buttons.push(['Mark fixed', 'fixed']);
  buttons.push(['Calibrated today', 'service'], ['Delete', 'delete']);

  for (const [label, action] of buttons) {
    const b = element('button', label);
    b.onclick = () => {
      if (action === 'delete' && !confirm(`Delete ${e.name}?`)) return;
      post('/api/' + action, { id: e.id });
    };
    actions.append(b);
  }

  li.append(
    element('strong', `${e.name} (${e.dept})${e.critical ? ', life support' : ''}`),
    element('p', `${e.status}: ${due}. Repair: ${e.state}. Breakdowns: ${e.breakdowns}. Priority: ${e.priority}`),
    actions
  );
  return li;
}

form.onsubmit = async event => {
  event.preventDefault();
  if (await post('/api/equipment', new FormData(form))) form.reset();
};
search.oninput = render;
load();
