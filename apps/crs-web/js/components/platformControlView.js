import { PLATFORM_APPS, esc } from '../utils/crsUtils.js';
import { state, can } from '../services/crsStore.js';
import { icon } from './icons.js';

export function renderPlatformControlView() {
    const editable = can('platform.config');

    return `
        <div class="page-hero">
            <div>
                <h1 class="page-hero-title">Platform Control Center (All 4 Apps)</h1>
                <p class="page-hero-sub">Remotely control <strong>admin-html</strong>, <strong>admin-apk</strong>, <strong>user-html</strong>, and <strong>user-apk</strong> from one HQ console — maintenance mode, announcements, APK force updates, payment modes, and feature flags.</p>
            </div>
            <div class="page-hero-actions">
                ${!editable ? `<span class="badge badge-warning">Read-only (Requires IT_TECH / Super Admin)</span>` : `<span class="badge badge-success">Live Control Enabled</span>`}
            </div>
        </div>

        <div class="grid-2">
            ${PLATFORM_APPS.map(app => {
                const cfg = state.platform_config?.[app.id] || {
                    maintenanceMode: false,
                    bannerText: '',
                    minVersionCode: 1,
                    latestVersionCode: 1,
                    forceUpdate: false,
                    marketplaceEnabled: true,
                    paymentModes: { onlineRazorpay: true, payAtHotel: true },
                    featureFlags: {}
                };
                const flags = cfg.featureFlags && typeof cfg.featureFlags === 'object' ? cfg.featureFlags : {};
                return `
                    <section class="panel" style="margin-bottom:0;" data-platform-card="${esc(app.id)}">
                        <div class="panel-header">
                            <div style="display:flex; align-items:center; gap:11px;">
                                <div class="dept-icon">${icon(app.type === 'APK' ? 'smartphone' : 'globe', 18)}</div>
                                <div>
                                    <div class="panel-title">${esc(app.label)}</div>
                                    <div class="panel-sub">${esc(app.id)} · ${esc(app.tech)}</div>
                                </div>
                            </div>
                            <span class="badge ${cfg.maintenanceMode ? 'badge-danger' : 'badge-success'}">${cfg.maintenanceMode ? 'MAINTENANCE' : 'LIVE'}</span>
                        </div>
                        <div class="panel-body" style="display:grid; gap:14px;">
                            <div style="display:flex; align-items:center; justify-content:space-between; gap:12px;">
                                <div>
                                    <div class="cell-primary">Maintenance Mode (Kill-Switch)</div>
                                    <div class="cell-sub">Temporarily pause client access with banner message</div>
                                </div>
                                <label class="switch is-danger">
                                    <input type="checkbox" data-pc-field="maintenanceMode" data-app-id="${esc(app.id)}" ${cfg.maintenanceMode ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                                    <span class="switch-track"></span>
                                </label>
                            </div>

                            <div class="field">
                                <label>Announcement Banner Text</label>
                                <input class="input" type="text" data-pc-field="bannerText" data-app-id="${esc(app.id)}" value="${esc(cfg.bannerText || '')}" placeholder="Shown inside app top bar…" ${editable ? '' : 'disabled'}>
                            </div>

                            ${app.type === 'APK' ? `
                                <div class="form-grid">
                                    <div class="field">
                                        <label>Min Version Code</label>
                                        <input class="input" type="number" min="1" data-pc-field="minVersionCode" data-app-id="${esc(app.id)}" value="${Number(cfg.minVersionCode || 1)}" ${editable ? '' : 'disabled'}>
                                    </div>
                                    <div class="field">
                                        <label>Latest Version Code</label>
                                        <input class="input" type="number" min="1" data-pc-field="latestVersionCode" data-app-id="${esc(app.id)}" value="${Number(cfg.latestVersionCode || 1)}" ${editable ? '' : 'disabled'}>
                                    </div>
                                </div>
                                <div style="display:flex; align-items:center; justify-content:space-between;">
                                    <div>
                                        <div class="cell-primary">Force Update Prompt</div>
                                        <div class="cell-sub">Block older APKs below Min Version Code</div>
                                    </div>
                                    <label class="switch is-danger">
                                        <input type="checkbox" data-pc-field="forceUpdate" data-app-id="${esc(app.id)}" ${cfg.forceUpdate ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                                        <span class="switch-track"></span>
                                    </label>
                                </div>
                            ` : ''}

                            ${app.id.startsWith('user_') ? `
                                <div style="display:flex; align-items:center; justify-content:space-between;">
                                    <span class="cell-primary">Marketplace Listings Live</span>
                                    <label class="switch">
                                        <input type="checkbox" data-pc-field="marketplaceEnabled" data-app-id="${esc(app.id)}" ${cfg.marketplaceEnabled !== false ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                                        <span class="switch-track"></span>
                                    </label>
                                </div>
                                <div style="display:flex; gap:18px; flex-wrap:wrap; padding-top:4px;">
                                    <label style="display:flex; align-items:center; gap:8px; font-size:12.5px; font-weight:600;">
                                        <input type="checkbox" data-pc-pay="onlineRazorpay" data-app-id="${esc(app.id)}" ${cfg.paymentModes?.onlineRazorpay !== false ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                                        Online Razorpay (CRS-First)
                                    </label>
                                    <label style="display:flex; align-items:center; gap:8px; font-size:12.5px; font-weight:600;">
                                        <input type="checkbox" data-pc-pay="payAtHotel" data-app-id="${esc(app.id)}" ${cfg.paymentModes?.payAtHotel !== false ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                                        Pay at Hotel
                                    </label>
                                </div>
                            ` : ''}

                            ${Object.keys(flags).length ? `
                                <div style="padding-top:10px; border-top:1px solid var(--border);">
                                    <div style="font-size:11px; font-weight:800; color:var(--text-muted); text-transform:uppercase; margin-bottom:8px;">Feature Flags</div>
                                    <div style="display:flex; gap:12px; flex-wrap:wrap;">
                                        ${Object.entries(flags).map(([k, v]) => `
                                            <label style="display:inline-flex; align-items:center; gap:6px; font-size:12.5px; font-weight:600; padding:5px 10px; border-radius:8px; background:var(--bg-subtle); border:1px solid var(--border);">
                                                <input type="checkbox" data-pc-flag="${esc(k)}" data-app-id="${esc(app.id)}" ${v ? 'checked' : ''} ${editable ? '' : 'disabled'}>
                                                ${esc(k)}
                                            </label>
                                        `).join('')}
                                    </div>
                                </div>
                            ` : ''}

                            ${editable ? `<div style="display:flex; justify-content:flex-end; padding-top:6px;"><button type="button" class="btn btn-primary btn-sm" data-save-platform="${esc(app.id)}">Save ${esc(app.label)} Config</button></div>` : ''}
                        </div>
                    </section>
                `;
            }).join('')}
        </div>
    `;
}
