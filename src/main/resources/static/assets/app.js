'use strict';

/*
 * Jobtracker – webbgränssnitt utan ramverk.
 *
 * Säkerhet: all text från API:et läggs in med textContent (aldrig innerHTML), så att en annons
 * som innehåller HTML eller script inte kan köras i webbläsaren (XSS). Länkar kontrolleras så att
 * bara http/https används.
 */

// ---------------------------------------------------------------------------
// Texter
// ---------------------------------------------------------------------------

const STATUS_LABELS = {
    INTERESTED: 'Intressant',
    APPLIED: 'Sökt',
    INTERVIEW: 'Intervju',
    OFFER: 'Erbjudande',
    REJECTED: 'Avslag',
};

const WARNING_LABELS = {
    UNKNOWN_SCOPE: 'Omfattning ej angiven',
    MAY_REQUIRE_EXPERIENCE: 'Texten kan kräva erfarenhet',
    MAY_REQUIRE_DRIVING_LICENSE: 'Texten kan kräva körkort',
};

const EXCLUSION_LABELS = {
    MISSING_LOCATION: 'saknar ort',
    TELEMARKETING: 'telefonförsäljning',
    EXPERIENCE_REQUIRED: 'kräver erfarenhet',
    DRIVING_LICENSE_REQUIRED: 'kräver körkort',
    PART_TIME_BELOW_80: 'under 80 %',
    ON_CALL_EMPLOYMENT: 'behovsanställning',
};

// ---------------------------------------------------------------------------
// Inloggning och tokens
// sessionStorage: tokens försvinner när fliken stängs, vilket begränsar skadan om datorn delas.
// ---------------------------------------------------------------------------

const tokens = {
    get access() { return sessionStorage.getItem('accessToken'); },
    get refresh() { return sessionStorage.getItem('refreshToken'); },
    save(response) {
        sessionStorage.setItem('accessToken', response.accessToken);
        sessionStorage.setItem('refreshToken', response.refreshToken);
    },
    clear() {
        sessionStorage.removeItem('accessToken');
        sessionStorage.removeItem('refreshToken');
    },
};

class ApiError extends Error {
    constructor(status, problem) {
        super((problem && problem.detail) || `Något gick fel (${status})`);
        this.status = status;
        this.fieldErrors = (problem && problem.errors) || {};
    }
}

/**
 * Anropar API:et. Om access-tokenet har gått ut (401) hämtas ett nytt med refresh-tokenet,
 * och anropet görs om en gång. Går inte det loggas användaren ut.
 */
async function api(path, { method = 'GET', body, auth = true, retry = true } = {}) {
    const headers = {};
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (auth && tokens.access) headers['Authorization'] = `Bearer ${tokens.access}`;

    const response = await fetch(path, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
    });

    if (response.status === 401 && auth && retry && tokens.refresh) {
        if (await refreshTokens()) {
            return api(path, { method, body, auth, retry: false });
        }
        logout(false);
        throw new ApiError(401, { detail: 'Du har blivit utloggad. Logga in igen.' });
    }

    if (!response.ok) {
        let problem = null;
        try { problem = await response.json(); } catch { /* inget JSON-svar */ }
        throw new ApiError(response.status, problem);
    }

    if (response.status === 204) return null;
    const type = response.headers.get('Content-Type') || '';
    return type.includes('json') ? response.json() : response.text();
}

async function refreshTokens() {
    try {
        const response = await fetch('/api/auth/refresh', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ refreshToken: tokens.refresh }),
        });
        if (!response.ok) return false;
        tokens.save(await response.json());
        return true;
    } catch {
        return false;
    }
}

async function login(email, password) {
    const response = await api('/api/auth/login', { method: 'POST', body: { email, password }, auth: false });
    tokens.save(response);
    await showApp();
}

async function logout(callServer = true) {
    const refreshToken = tokens.refresh;
    tokens.clear();
    if (callServer && refreshToken) {
        try {
            await api('/api/auth/logout', { method: 'POST', body: { refreshToken }, auth: false });
        } catch { /* utloggad lokalt ändå */ }
    }
    showLogin();
}

// ---------------------------------------------------------------------------
// Hjälpmetoder för att bygga HTML säkert
// ---------------------------------------------------------------------------

/** Skapar ett element. Barn som är strängar blir textnoder – aldrig HTML. */
function el(tag, attributes = {}, ...children) {
    const element = document.createElement(tag);
    for (const [key, value] of Object.entries(attributes)) {
        if (value === null || value === undefined || value === false) continue;
        if (key.startsWith('on')) element.addEventListener(key.slice(2), value);
        else if (key === 'className') element.className = value;
        else element.setAttribute(key, value === true ? '' : value);
    }
    for (const child of children.flat()) {
        if (child === null || child === undefined || child === false) continue;
        element.append(child instanceof Node ? child : document.createTextNode(String(child)));
    }
    return element;
}

/** Bara http- och https-länkar. En annons med "javascript:..." som länk ska inte kunna köra kod. */
function safeUrl(url) {
    try {
        const parsed = new URL(url, window.location.origin);
        return parsed.protocol === 'http:' || parsed.protocol === 'https:' ? parsed.href : null;
    } catch {
        return null;
    }
}

function externalLink(url, text = 'Visa annons') {
    const href = safeUrl(url);
    return href ? el('a', { href, target: '_blank', rel: 'noopener noreferrer' }, text) : null;
}

function joinMeta(...parts) {
    return parts.filter(Boolean).join(' · ');
}

function formatDate(value) {
    return value ? new Date(value).toLocaleDateString('sv-SE') : null;
}

let toastTimer;
function toast(message, isError = false) {
    const box = document.getElementById('toast');
    box.textContent = message;
    box.classList.toggle('error', isError);
    box.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { box.hidden = true; }, 3500);
}

/** Kör en åtgärd, visar fel som toast och låser knappen medan den pågår. */
async function withFeedback(button, action) {
    if (button) button.disabled = true;
    try {
        await action();
    } catch (error) {
        toast(error.message, true);
    } finally {
        if (button) button.disabled = false;
    }
}

function setList(container, items, emptyText) {
    container.replaceChildren(...(items.length ? items : [el('p', { className: 'empty' }, emptyText)]));
}

// ---------------------------------------------------------------------------
// Vyer
// ---------------------------------------------------------------------------

function showLogin() {
    document.getElementById('app-view').hidden = true;
    document.getElementById('login-view').hidden = false;
}

async function showApp() {
    const me = await api('/api/me');
    document.getElementById('user-email').textContent = me.email;
    document.getElementById('login-view').hidden = true;
    document.getElementById('app-view').hidden = false;
    openTab('applications');
}

const tabLoaders = {
    'applications': loadApplications,
    'search': () => {},
    'entry-level': loadProfiles,
    'saved-searches': loadSavedSearches,
    'profile': loadSkills,
};

function openTab(name) {
    document.querySelectorAll('.tab').forEach(tab => tab.classList.toggle('active', tab.dataset.tab === name));
    document.querySelectorAll('.tab-panel').forEach(panel => { panel.hidden = panel.id !== `tab-${name}`; });
    withFeedback(null, tabLoaders[name]);
}

// ---------------------------------------------------------------------------
// Mina ansökningar
// ---------------------------------------------------------------------------

async function loadApplications() {
    const status = document.getElementById('status-filter').value;
    const query = status ? `?status=${encodeURIComponent(status)}` : '';
    const applications = await api(`/api/applications${query}`);
    setList(document.getElementById('application-list'),
        applications.map(renderApplication),
        'Inga ansökningar ännu. Lägg till en manuellt eller importera från Platsbanken.');
}

function renderApplication(application) {
    const statusSelect = el('select', {
        'aria-label': 'Status',
        onchange: event => withFeedback(event.target, async () => {
            await api(`/api/applications/${application.id}/status`, {
                method: 'PATCH', body: { status: event.target.value },
            });
            toast('Status uppdaterad');
        }),
    }, Object.entries(STATUS_LABELS).map(([value, label]) =>
        el('option', { value, selected: value === application.status }, label)));

    const deleteButton = el('button', {
        className: 'small',
        onclick: event => {
            if (!confirm(`Ta bort "${application.title}"?`)) return;
            withFeedback(event.target, async () => {
                await api(`/api/applications/${application.id}`, { method: 'DELETE' });
                await loadApplications();
            });
        },
    }, 'Ta bort');

    return el('div', { className: 'item' },
        el('div', { className: 'item-main' },
            el('div', { className: 'item-title' }, application.title),
            el('div', { className: 'item-meta' }, joinMeta(
                application.company,
                application.location,
                application.deadline && `Sista dag ${formatDate(application.deadline)}`)),
            el('div', { className: 'badges' },
                application.source === 'PLATSBANKEN' && el('span', { className: 'badge' }, 'Platsbanken'),
                externalLink(application.url)),
            application.notes && el('div', { className: 'item-notes' }, application.notes)),
        el('div', { className: 'item-actions' }, statusSelect, deleteButton));
}

// ---------------------------------------------------------------------------
// Import (delas av sökning och bredare sökning)
// ---------------------------------------------------------------------------

function importButton(ad) {
    if (ad.alreadyImported) {
        return el('span', { className: 'badge ok' }, 'Sparad');
    }
    return el('button', {
        className: 'small primary',
        onclick: event => withFeedback(event.target, async () => {
            await api(`/api/platsbanken/ads/${encodeURIComponent(ad.id)}/import`, { method: 'POST' });
            event.target.replaceWith(el('span', { className: 'badge ok' }, 'Sparad'));
            toast('Annonsen är sparad i Mina ansökningar');
        }),
    }, 'Spara');
}

// ---------------------------------------------------------------------------
// Sök på Platsbanken
// ---------------------------------------------------------------------------

async function search(form) {
    const q = form.q.value.trim();
    const params = new URLSearchParams({ q, limit: '30', sortByMatch: String(form.sortByMatch.checked) });
    const result = await api(`/api/platsbanken/search?${params}`);

    document.getElementById('search-summary').textContent =
        `${result.total} annonser hittades. Visar de ${result.ads.length} första.`;
    setList(document.getElementById('search-results'),
        result.ads.map(renderSearchAd),
        'Inga annonser matchade sökningen.');
}

function renderSearchAd(ad) {
    return el('div', { className: 'item' },
        el('div', { className: 'item-main' },
            el('div', { className: 'item-title' }, ad.title),
            el('div', { className: 'item-meta' }, joinMeta(
                ad.employer, ad.location, ad.deadline && `Sista dag ${formatDate(ad.deadline)}`)),
            el('div', { className: 'badges' },
                ad.matchScore !== null && ad.matchScore !== undefined &&
                    el('span', { className: 'badge score' }, `Matchning ${ad.matchScore} %`),
                (ad.matchedSkills || []).map(skill => el('span', { className: 'badge' }, skill)),
                externalLink(ad.url))),
        el('div', { className: 'item-actions' }, importButton(ad)));
}

// ---------------------------------------------------------------------------
// Bredare sökning
// ---------------------------------------------------------------------------

let profilesLoaded = false;

async function loadProfiles() {
    if (profilesLoaded) return;
    const profiles = await api('/api/platsbanken/entry-level/profiles');
    document.getElementById('profile-buttons').replaceChildren(...profiles.map(profile =>
        el('button', {
            title: profile.description,
            onclick: event => withFeedback(event.target, () => searchEntryLevel(profile)),
        }, profile.label)));
    profilesLoaded = true;
}

async function searchEntryLevel(profile) {
    const summary = document.getElementById('entry-level-summary');
    summary.textContent = `Hämtar ${profile.label.toLowerCase()}…`;

    const result = await api(`/api/platsbanken/entry-level?profile=${encodeURIComponent(profile.id)}&limit=30`);

    const excluded = Object.entries(result.excluded || {})
        .map(([reason, count]) => `${count} ${EXCLUSION_LABELS[reason] || reason}`);
    summary.textContent = `${profile.label}: ${result.ads.length} annonser av ${result.scanned} genomgångna.`
        + (excluded.length ? ` Bortsorterade: ${excluded.join(', ')}.` : '');

    setList(document.getElementById('entry-level-results'),
        result.ads.map(renderEntryLevelAd),
        'Inga annonser passade filtren just nu.');
}

function renderEntryLevelAd(ad) {
    return el('div', { className: 'item' },
        el('div', { className: 'item-main' },
            el('div', { className: 'item-title' }, ad.title),
            el('div', { className: 'item-meta' }, joinMeta(
                ad.employer, ad.location, ad.scope, ad.employmentType,
                ad.deadline && `Sista dag ${formatDate(ad.deadline)}`)),
            el('div', { className: 'badges' },
                ad.occupation && el('span', { className: 'badge' }, ad.occupation),
                (ad.warnings || []).map(warning =>
                    el('span', { className: 'badge warn' }, WARNING_LABELS[warning] || warning)),
                externalLink(ad.url))),
        el('div', { className: 'item-actions' }, importButton(ad)));
}

// ---------------------------------------------------------------------------
// Bevakningar
// ---------------------------------------------------------------------------

async function loadSavedSearches() {
    const searches = await api('/api/saved-searches');
    setList(document.getElementById('saved-search-list'),
        searches.map(renderSavedSearch),
        'Inga bevakningar ännu.');
}

function renderSavedSearch(savedSearch) {
    const hitsContainer = el('div', { className: 'hits', hidden: true });

    async function showHits() {
        const hits = await api(`/api/saved-searches/${savedSearch.id}/hits`);
        setList(hitsContainer, hits.map(hit => el('div', { className: 'item' },
            el('div', { className: 'item-main' },
                el('div', { className: 'item-title' }, hit.title, hit.seen ? '' : ' •'),
                el('div', { className: 'item-meta' }, joinMeta(hit.employer, hit.location,
                    `Hittad ${formatDate(hit.foundAt)}`)),
                el('div', { className: 'badges' }, externalLink(hit.url))),
            el('div', { className: 'item-actions' }, importButton({ id: hit.adId, alreadyImported: false })))),
            'Inga träffar ännu. Klicka på "Kör nu".');
        hitsContainer.hidden = false;
    }

    const actions = el('div', { className: 'item-actions' },
        el('button', {
            className: 'small',
            onclick: event => withFeedback(event.target, async () => {
                const result = await api(`/api/saved-searches/${savedSearch.id}/run`, { method: 'POST' });
                toast(`${result.newHits} nya annonser`);
                await loadSavedSearches();
            }),
        }, 'Kör nu'),
        el('button', {
            className: 'small',
            onclick: event => withFeedback(event.target, async () => {
                if (!hitsContainer.hidden) { hitsContainer.hidden = true; return; }
                await showHits();
                if (savedSearch.unseenHits > 0) {
                    await api(`/api/saved-searches/${savedSearch.id}/hits/mark-seen`, { method: 'POST' });
                }
            }),
        }, 'Visa träffar'),
        el('button', {
            className: 'small',
            onclick: event => {
                if (!confirm(`Ta bort bevakningen "${savedSearch.name}"?`)) return;
                withFeedback(event.target, async () => {
                    await api(`/api/saved-searches/${savedSearch.id}`, { method: 'DELETE' });
                    await loadSavedSearches();
                });
            },
        }, 'Ta bort'));

    return el('div', { className: 'item', style: 'flex-direction: column' },
        el('div', { className: 'row between', style: 'width: 100%; margin: 0' },
            el('div', { className: 'item-main' },
                el('div', { className: 'item-title' }, savedSearch.name),
                el('div', { className: 'item-meta' }, joinMeta(
                    `"${savedSearch.query}"`,
                    savedSearch.lastRunAt ? `Senast körd ${formatDate(savedSearch.lastRunAt)}` : 'Aldrig körd')),
                savedSearch.unseenHits > 0 &&
                    el('div', { className: 'badges' },
                        el('span', { className: 'badge score' }, `${savedSearch.unseenHits} nya`))),
            actions),
        hitsContainer);
}

// ---------------------------------------------------------------------------
// Profil
// ---------------------------------------------------------------------------

async function loadSkills() {
    const result = await api('/api/me/skills');
    document.querySelector('#skills-form textarea').value = result.skills.join('\n');
}

async function exportData() {
    const data = await api('/api/me/export');
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
    const link = el('a', { href: URL.createObjectURL(blob), download: 'jobtracker-export.json' });
    link.click();
    URL.revokeObjectURL(link.href);
}

// ---------------------------------------------------------------------------
// Koppla ihop knappar och formulär
// ---------------------------------------------------------------------------

function showFieldErrors(error) {
    const fields = Object.entries(error.fieldErrors || {}).map(([field, message]) => `${field}: ${message}`);
    return fields.length ? `${error.message} – ${fields.join(', ')}` : error.message;
}

function loginErrorText(error) {
    if (error.status === 401) return 'Fel e-post eller lösenord.';
    if (error.status === 429) return 'För många misslyckade försök. Vänta en kvart och försök igen.';
    return error.message;
}

function setupEventHandlers() {
    const loginMessage = document.getElementById('login-message');

    document.getElementById('login-form').addEventListener('submit', async event => {
        event.preventDefault();
        const form = event.target;
        loginMessage.textContent = '';
        loginMessage.classList.remove('ok');
        try {
            await login(form.email.value, form.password.value);
            form.reset();
        } catch (error) {
            loginMessage.textContent = loginErrorText(error);
        }
    });

    document.getElementById('register-form').addEventListener('submit', async event => {
        event.preventDefault();
        const form = event.target;
        loginMessage.classList.remove('ok');
        try {
            await api('/api/auth/register', {
                method: 'POST', auth: false,
                body: { email: form.email.value, password: form.password.value },
            });
            await login(form.email.value, form.password.value);
            form.reset();
        } catch (error) {
            loginMessage.textContent = error.status === 403
                ? 'Registrering är avstängd i den här versionen.'
                : showFieldErrors(error);
        }
    });

    document.getElementById('logout-button').addEventListener('click', () => logout());

    document.querySelectorAll('.tab').forEach(tab =>
        tab.addEventListener('click', () => openTab(tab.dataset.tab)));

    // Ansökningar
    const statusFilter = document.getElementById('status-filter');
    Object.entries(STATUS_LABELS).forEach(([value, label]) => statusFilter.append(el('option', { value }, label)));
    statusFilter.addEventListener('change', () => withFeedback(null, loadApplications));

    document.getElementById('application-form').addEventListener('submit', event => {
        event.preventDefault();
        const form = event.target;
        withFeedback(form.querySelector('button'), async () => {
            await api('/api/applications', {
                method: 'POST',
                body: {
                    title: form.title.value,
                    company: form.company.value,
                    location: form.location.value || null,
                    url: form.url.value || null,
                    deadline: form.deadline.value || null,
                    notes: form.notes.value || null,
                },
            });
            form.reset();
            toast('Ansökan sparad');
            await loadApplications();
        });
    });

    // Sök
    document.getElementById('search-form').addEventListener('submit', event => {
        event.preventDefault();
        withFeedback(event.target.querySelector('button'), () => search(event.target));
    });

    // Bevakningar
    document.getElementById('saved-search-form').addEventListener('submit', event => {
        event.preventDefault();
        const form = event.target;
        withFeedback(form.querySelector('button'), async () => {
            await api('/api/saved-searches', {
                method: 'POST', body: { name: form.name.value, query: form.query.value },
            });
            form.reset();
            await loadSavedSearches();
        });
    });

    // Profil
    document.getElementById('skills-form').addEventListener('submit', event => {
        event.preventDefault();
        const skills = event.target.skills.value.split(/[\n,]/).map(skill => skill.trim()).filter(Boolean);
        withFeedback(event.target.querySelector('button'), async () => {
            const result = await api('/api/me/skills', { method: 'PUT', body: { skills } });
            event.target.skills.value = result.skills.join('\n');
            toast('Färdigheter sparade');
        });
    });

    document.getElementById('export-button').addEventListener('click', event =>
        withFeedback(event.target, exportData));

    document.getElementById('delete-account-form').addEventListener('submit', event => {
        event.preventDefault();
        if (!confirm('Är du säker? Kontot och all data raderas för gott.')) return;
        const form = event.target;
        withFeedback(form.querySelector('button'), async () => {
            await api('/api/me', { method: 'DELETE', body: { password: form.password.value } });
            tokens.clear();
            showLogin();
            const message = document.getElementById('login-message');
            message.textContent = 'Kontot är raderat.';
            message.classList.add('ok');
        });
    });
}

// ---------------------------------------------------------------------------
// Start
// ---------------------------------------------------------------------------

document.addEventListener('DOMContentLoaded', async () => {
    setupEventHandlers();
    if (!tokens.access) {
        showLogin();
        return;
    }
    try {
        await showApp();   // fortfarande inloggad sedan tidigare i samma flik
    } catch {
        tokens.clear();
        showLogin();
    }
});
