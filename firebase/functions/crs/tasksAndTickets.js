'use strict';

const { HttpsError, onCall } = require('firebase-functions/v2/https');
const {
    REGION,
    DEPARTMENT_IDS,
    TASK_STATUSES,
    TASK_PRIORITIES
} = require('./constants');
const { writeAuditLog } = require('./auditLogger');
const { resolveCrsActor, assertCrsPermission } = require('./authClaims');
const { SLA_HOURS_BY_PRIORITY, isSlaBreached, computeDefaultDueAt } = require('./tasksMath');

function createTasksCallables(database) {
    const createCrsTask = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        assertCrsPermission(actor, 'tasks.manage');

        const data = request.data || {};
        const title = String(data.title || '').trim().slice(0, 160);
        const description = String(data.description || '').trim().slice(0, 2000);
        const department = String(data.department || 'CALL_CENTER').trim().toUpperCase();
        const priority = String(data.priority || 'MEDIUM').trim().toUpperCase();
        const assigneeUid = String(data.assigneeUid || '').trim().slice(0, 128);
        const relatedHotelId = String(data.relatedHotelId || '').trim().slice(0, 80);
        const relatedBookingId = String(data.relatedBookingId || '').trim().slice(0, 120);

        if (!title) {
            throw new HttpsError('invalid-argument', 'Task title is required.');
        }
        if (!DEPARTMENT_IDS.includes(department)) {
            throw new HttpsError('invalid-argument', 'Invalid department ID.');
        }
        if (!TASK_PRIORITIES.includes(priority)) {
            throw new HttpsError('invalid-argument', 'Invalid priority.');
        }

        const now = Date.now();
        const dueAt = Number(data.dueAt) > 0 ? Number(data.dueAt) : computeDefaultDueAt(priority, now);
        const ref = database.ref('crs/tasks').push();
        const task = {
            id: ref.key,
            title,
            description,
            department,
            priority,
            status: 'OPEN',
            assigneeUid,
            relatedHotelId,
            relatedBookingId,
            createdByUid: actor.uid,
            createdByName: actor.name || actor.email || actor.uid,
            dueAt,
            createdAt: now,
            updatedAt: now
        };
        await ref.set(task);

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: 'TASK_CREATED',
            targetPath: `crs/tasks/${task.id}`,
            after: { title, department, priority, assigneeUid, relatedHotelId }
        });

        return { ok: true, task };
    });

    const updateCrsTaskStatus = onCall({ region: REGION }, async request => {
        const actor = await resolveCrsActor(database, request);
        assertCrsPermission(actor, 'tasks.manage');

        const taskId = String(request.data?.taskId || '').trim();
        const status = String(request.data?.status || '').trim().toUpperCase();
        const comment = String(request.data?.comment || '').trim().slice(0, 1000);
        if (!taskId || !TASK_STATUSES.includes(status)) {
            throw new HttpsError('invalid-argument', 'Valid taskId and status are required.');
        }

        const ref = database.ref(`crs/tasks/${taskId}`);
        const snap = await ref.once('value');
        if (!snap.exists()) throw new HttpsError('not-found', 'Task not found.');
        const before = snap.val();

        const patch = {
            status,
            updatedAt: Date.now(),
            ...(request.data?.assigneeUid !== undefined ? { assigneeUid: String(request.data.assigneeUid || '').slice(0, 128) } : {})
        };
        await ref.update(patch);

        if (comment) {
            await ref.child('comments').push({
                authorUid: actor.uid,
                authorName: actor.name || actor.email || actor.uid,
                authorDept: actor.primaryDept,
                text: comment,
                createdAt: Date.now()
            });
        }

        await writeAuditLog(database, {
            actorUid: actor.uid,
            actorEmail: actor.email,
            actorDept: actor.primaryDept,
            action: 'TASK_UPDATED',
            targetPath: `crs/tasks/${taskId}`,
            before: { status: before.status, assigneeUid: before.assigneeUid || '' },
            after: { status, assigneeUid: patch.assigneeUid ?? before.assigneeUid ?? '' }
        });

        return { ok: true, taskId, status };
    });

    return { createCrsTask, updateCrsTaskStatus };
}

module.exports = {
    SLA_HOURS_BY_PRIORITY,
    isSlaBreached,
    computeDefaultDueAt,
    createTasksCallables
};
