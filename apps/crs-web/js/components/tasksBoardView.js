import { DEPARTMENTS, DEPT_BY_ID, esc, formatRelativeTime, badgeClassForStatus, isSlaBreached } from '../utils/crsUtils.js';
import { state, getAllTasks, getAllUsers, getMergedProperties } from '../services/crsStore.js';
import { icon } from './icons.js';
import { emptyStateHtml } from './uiKit.js';

const COLS = [
    { id: 'OPEN', label: 'Open' },
    { id: 'IN_PROGRESS', label: 'In Progress' },
    { id: 'REVIEW', label: 'Review' },
    { id: 'DONE', label: 'Done' }
];

export function renderTasksBoardView() {
    const tasks = getAllTasks();
    const users = getAllUsers();
    const hotels = getMergedProperties();
    const userLabel = uid => users.find(u => u.uid === uid)?.name || (uid ? uid.slice(0, 8) : 'Unassigned');
    const hotelLabel = id => hotels.find(h => h.hotelId === id)?.hotelName || id;

    const filtered = state.taskDeptFilter === 'ALL'
        ? tasks
        : tasks.filter(t => t.department === state.taskDeptFilter);

    return `
        <div class="page-hero">
            <div>
                <h1 class="page-hero-title">Unified Task &amp; Ticket Board</h1>
                <p class="page-hero-sub">Assign, track, and escalate work across all 16 StayDesk departments with SLA countdowns and audit history.</p>
            </div>
            <div class="page-hero-actions">
                <div class="segmented">
                    <button type="button" class="seg-btn ${state.taskViewMode === 'kanban' ? 'active' : ''}" data-task-mode="kanban">Kanban</button>
                    <button type="button" class="seg-btn ${state.taskViewMode === 'table' ? 'active' : ''}" data-task-mode="table">Table</button>
                </div>
                <button type="button" class="btn btn-primary" data-open-create-task>${icon('plus', 16)}<span>New Task</span></button>
            </div>
        </div>

        <div class="panel">
            <div class="toolbar">
                <select id="task-dept-filter" class="select" aria-label="Filter by department">
                    <option value="ALL" ${state.taskDeptFilter === 'ALL' ? 'selected' : ''}>All 16 Departments (${tasks.length})</option>
                    ${DEPARTMENTS.map(d => `<option value="${esc(d.id)}" ${state.taskDeptFilter === d.id ? 'selected' : ''}>${esc(d.name)}</option>`).join('')}
                </select>
                <span class="cell-sub">Showing <strong>${filtered.length}</strong> tasks</span>
            </div>

            <div class="panel-body">
                ${state.taskViewMode === 'kanban' ? `
                    <div class="kanban-grid">
                        ${COLS.map(col => {
                            const items = filtered.filter(t => (t.status || 'OPEN') === col.id);
                            return `
                                <div class="kanban-col">
                                    <div class="kanban-col-head">
                                        <span class="kanban-col-title">${esc(col.label)}</span>
                                        <span class="badge">${items.length}</span>
                                    </div>
                                    ${items.map(t => {
                                        const breached = isSlaBreached(t);
                                        const dept = DEPT_BY_ID[t.department];
                                        return `
                                            <article class="kanban-card" data-open-task="${esc(t.id)}">
                                                <div style="display:flex; align-items:center; justify-content:space-between; gap:6px; flex-wrap:wrap;">
                                                    <span class="badge ${badgeClassForStatus(t.priority)}">${esc(t.priority || 'MEDIUM')}</span>
                                                    <span class="badge">${esc(dept?.shortName || t.department)}</span>
                                                </div>
                                                <div class="kanban-card-title">${esc(t.title)}</div>
                                                ${t.relatedHotelId ? `<div class="cell-sub" style="margin-bottom:6px;">${esc(hotelLabel(t.relatedHotelId))}</div>` : ''}
                                                <div class="kanban-card-meta">
                                                    <span>${esc(userLabel(t.assigneeUid))}</span>
                                                    <span style="${breached ? 'color:var(--danger); font-weight:700;' : ''}">${breached ? 'SLA Breached' : esc(formatRelativeTime(t.dueAt))}</span>
                                                </div>
                                            </article>
                                        `;
                                    }).join('') || `<div class="cell-sub" style="text-align:center; padding:18px 8px;">No tasks</div>`}
                                </div>
                            `;
                        }).join('')}
                    </div>
                ` : (filtered.length ? `
                    <div class="table-wrap">
                        <table class="data-table">
                            <thead><tr><th>Task</th><th>Department</th><th>Priority</th><th>Status</th><th>Assignee</th><th>SLA Due</th></tr></thead>
                            <tbody>
                                ${filtered.map(t => {
                                    const breached = isSlaBreached(t);
                                    return `
                                        <tr class="is-clickable" data-open-task="${esc(t.id)}">
                                            <td><div class="cell-primary">${esc(t.title)}</div><div class="cell-sub">${esc(t.relatedHotelId ? hotelLabel(t.relatedHotelId) : 'General HQ')}</div></td>
                                            <td><span class="badge">${esc(DEPT_BY_ID[t.department]?.shortName || t.department)}</span></td>
                                            <td><span class="badge ${badgeClassForStatus(t.priority)}">${esc(t.priority)}</span></td>
                                            <td><span class="badge ${badgeClassForStatus(t.status)}">${esc(t.status)}</span></td>
                                            <td>${esc(userLabel(t.assigneeUid))}</td>
                                            <td style="${breached ? 'color:var(--danger); font-weight:700;' : ''}">${breached ? 'BREACHED · ' : ''}${esc(formatRelativeTime(t.dueAt))}</td>
                                        </tr>
                                    `;
                                }).join('')}
                            </tbody>
                        </table>
                    </div>
                ` : emptyStateHtml('kanban', 'No tasks in this queue', 'Create a new task to assign work to any department.'))}
            </div>
        </div>
    `;
}

export function bindTasksViewEvents(rerender) {
    document.querySelectorAll('[data-task-mode]').forEach(btn => {
        btn.addEventListener('click', () => {
            state.taskViewMode = btn.getAttribute('data-task-mode');
            rerender();
        });
    });
    document.getElementById('task-dept-filter')?.addEventListener('change', e => {
        state.taskDeptFilter = e.target.value;
        rerender();
    });
}
