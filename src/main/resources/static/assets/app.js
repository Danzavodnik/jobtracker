'use strict';

/*
 * Jobtracker – webbgränssnitt utan ramverk.
 *
 * Säkerhet: all text från API:et läggs in med textContent (aldrig innerHTML), så att en annons
 * som innehåller HTML eller script inte kan köras i webbläsaren (XSS). Länkar kontrolleras så att
 * bara http/https används.
 */

// ===========================================================================
// Texter
// ===========================================================================

const STATUS_LABELS = {
    INTERESTED: 'Intressant',
    APPLIED: 'Sökt',
    INTERVIEW: 'Intervju',
    OFFER: 'Erbjudande',
    REJECTED: 'Avslag',
};

const SOURCE_LABELS = {
    PLATSBANKEN: 'Platsbanken',
    SPONTANEOUS: 'Spontanansökan',
    MANUAL: 'Eget',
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

const PAGE_SIZE = 25;
const MAX_OFFSET = 2000;   // samma tak som API:et

// ===========================================================================
// Inloggning och tokens
// sessionStorage: tokens försvinner när fliken stängs, vilket begränsar skadan om datorn delas.
// ===========================================================================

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
        super(friendlyMessage(status, problem));
        this.status = status;
        this.fieldErrors = (problem && problem.errors) || {};
    }
}

/** API:et svarar på engelska; här översätts de vanligaste felen till begriplig svenska. */
function friendlyMessage(status, problem) {
    const detail = (problem && problem.detail) || '';
    if (status === 502) return 'Platsbanken svarar inte just nu. Försök igen om en stund.';
    if (status === 409 && /already imported/i.test(detail)) return 'Annonsen är redan sparad.';
    if (status === 409 && /maximum|limit/i.test(detail)) return 'Du har nått maxantalet bevakningar. Ta bort en först.';
    if (status === 409 && /not marked as applied/i.test(detail)) return 'Markera jobbet som sökt först.';
    if (status === 400 && /needs a search text/i.test(detail)) return 'Ange ett sökord eller minst ett filter.';
    if (status === 400 && problem && problem.errors) {
        const fields = Object.values(problem.errors).join(', ');
        return `Kontrollera uppgifterna: ${fields}`;
    }
    if (status === 404) return 'Hittades inte. Den kan ha tagits bort.';
    return detail || `Något gick fel (${status}).`;
}

/**
 * Anropar API:et. Om access-tokenet har gått ut (401) hämtas ett nytt med refresh-tokenet,
 * och anropet görs om en gång. Går inte det loggas användaren ut.
 *
 * @param as 'json' (standard) eller 'blob' för filnedladdningar
 */
async function api(path, { method = 'GET', body, auth = true, retry = true, as = 'json' } = {}) {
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
            return api(path, { method, body, auth, retry: false, as });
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
    if (as === 'blob') return response.blob();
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

// ===========================================================================
// Hjälpmetoder
// ===========================================================================

/** Skapar ett element. Barn som är strängar blir textnoder – aldrig HTML. */
function el(tag, attributes = {}, ...children) {
    const element = document.createElement(tag);
    for (const [key, value] of Object.entries(attributes)) {
        if (value === null || value === undefined || value === false) continue;
        if (key.startsWith('on')) element.addEventListener(key.slice(2), value);
        else if (key === 'className') element.className = value;
        else if (key === 'value') element.value = value;
        else element.setAttribute(key, value === true ? '' : value);
    }
    for (const child of children.flat()) {
        if (child === null || child === undefined || child === false) continue;
        element.append(child instanceof Node ? child : document.createTextNode(String(child)));
    }
    return element;
}

const $ = id => document.getElementById(id);

/** Bara http- och https-länkar. En annons med "javascript:..." som länk ska inte kunna köra kod. */
function safeUrl(url) {
    if (!url) return null;
    try {
        const parsed = new URL(url, window.location.origin);
        return parsed.protocol === 'http:' || parsed.protocol === 'https:' ? parsed.href : null;
    } catch {
        return null;
    }
}

function externalLink(url, text = 'Öppna annonsen ↗') {
    const href = safeUrl(url);
    return href ? el('a', { href, target: '_blank', rel: 'noopener noreferrer' }, text) : null;
}

function joinMeta(...parts) {
    return parts.filter(Boolean).join(' · ');
}

/** "2026-12-14" -> Date i lokal tid (new Date("2026-12-14") tolkas annars som UTC). */
function parseDate(value) {
    if (!value) return null;
    if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
        const [y, m, d] = value.split('-').map(Number);
        return new Date(y, m - 1, d);
    }
    return new Date(value);
}

function formatDate(value) {
    const date = parseDate(value);
    return date ? date.toLocaleDateString('sv-SE', { day: 'numeric', month: 'short', year: 'numeric' }) : null;
}

function isoDate(date) {
    const pad = n => String(n).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function today() {
    return isoDate(new Date());
}

/** "i dag 09:30", "i går 14:05", "3 dagar sedan" eller ett datum. */
function formatPublished(value) {
    const date = parseDate(value);
    if (!date) return null;
    const time = date.toLocaleTimeString('sv-SE', { hour: '2-digit', minute: '2-digit' });
    const startOfDay = d => new Date(d.getFullYear(), d.getMonth(), d.getDate());
    const days = Math.round((startOfDay(new Date()) - startOfDay(date)) / 86_400_000);
    if (days <= 0) return `i dag ${time}`;
    if (days === 1) return `i går ${time}`;
    if (days < 7) return `${days} dagar sedan`;
    return formatDate(value);
}

function isFresh(value) {
    const date = parseDate(value);
    return date && (Date.now() - date.getTime()) < 86_400_000;
}

let toastTimer;
function toast(message, isError = false) {
    $('toast-text').textContent = message;
    $('toast').classList.toggle('error', isError);
    $('toast').querySelector('.title-text').textContent = isError ? 'Fel' : 'Meddelande';
    $('toast').hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { $('toast').hidden = true; }, isError ? 6000 : 3500);
}

function setStatus(text) {
    $('status-text').textContent = text;
}

/** Kör en åtgärd, visar fel som meddelande och låser knappen medan den pågår. */
async function withFeedback(button, action) {
    if (button) button.disabled = true;
    try {
        await action();
    } catch (error) {
        toast(error.message, true);
        setStatus('Ett fel uppstod');
    } finally {
        if (button) button.disabled = false;
    }
}

function setList(container, items, emptyText) {
    container.replaceChildren(...(items.length ? items : [el('p', { className: 'empty' }, emptyText)]));
}

function downloadBlob(blob, filename) {
    const link = el('a', { href: URL.createObjectURL(blob), download: filename });
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
}

// ===========================================================================
// Sökalternativ (län, kommuner, omfattning, anställningsform) – hämtas en gång
// ===========================================================================

let optionsPromise = null;
const labels = new Map();   // id -> namn, för att beskriva sparade bevakningar

function loadSearchOptions() {
    if (!optionsPromise) {
        optionsPromise = api('/api/search-options').then(options => {
            for (const region of options.regions) {
                labels.set(region.id, region.label);
                for (const municipality of region.municipalities) labels.set(municipality.id, municipality.label);
            }
            for (const option of [...options.worktimeExtents, ...options.employmentTypes]) {
                labels.set(option.id, option.label);
            }
            return options;
        }).catch(error => {
            optionsPromise = null;   // försök igen nästa gång
            throw error;
        });
    }
    return optionsPromise;
}

function checkboxList(container, name, options) {
    container.replaceChildren(...options.map(option =>
        el('label', { className: 'check' },
            el('input', { type: 'checkbox', name, value: option.id }), option.label)));
}

// ===========================================================================
// Ortväljare – används både i sökningen och i den bredare sökningen
// ===========================================================================

const pickers = {};

class LocationPicker {
    constructor(container) {
        this.container = container;
        this.selected = [];   // { type: 'region' | 'municipality', id, label }
        this.regionSelect = el('select', { 'aria-label': 'Län' }, el('option', { value: '' }, 'Välj län…'));
        this.municipalitySelect = el('select', { 'aria-label': 'Kommun', disabled: true },
            el('option', { value: '' }, 'Hela länet'));
        this.addButton = el('button', { type: 'button', className: 'small', disabled: true,
            onclick: () => this.add() }, 'Lägg till');
        this.chips = el('div', { className: 'chips' });
        this.regionSelect.addEventListener('change', () => this.onRegionChange());
        container.replaceChildren(el('span', { className: 'muted' }, 'Laddar orter…'));
        this.regions = [];
    }

    setOptions(regions) {
        if (this.regions.length) return;   // redan ifyllt (t.ex. efter en ny inloggning)
        this.regions = regions;
        this.regionSelect.append(...regions.map(region => el('option', { value: region.id }, region.label)));
        this.container.replaceChildren(
            this.regionSelect,
            el('div', { className: 'picker-row' }, this.municipalitySelect, this.addButton),
            this.chips);
        this.renderChips();
    }

    showError() {
        this.container.replaceChildren(el('small', {},
            'Ortlistan kunde inte hämtas. Skriv orten som sökord i stället, eller försök igen senare.'));
    }

    onRegionChange() {
        const region = this.regions.find(r => r.id === this.regionSelect.value);
        this.municipalitySelect.replaceChildren(el('option', { value: '' }, 'Hela länet'),
            ...(region ? region.municipalities.map(m => el('option', { value: m.id }, m.label)) : []));
        this.municipalitySelect.disabled = !region;
        this.addButton.disabled = !region;
    }

    add() {
        const region = this.regions.find(r => r.id === this.regionSelect.value);
        if (!region) return;
        const municipalityId = this.municipalitySelect.value;
        const item = municipalityId
            ? { type: 'municipality', id: municipalityId, label: labels.get(municipalityId) }
            : { type: 'region', id: region.id, label: region.label };
        if (!this.selected.some(s => s.id === item.id)) this.selected.push(item);
        this.municipalitySelect.value = '';
        this.renderChips();
    }

    remove(id) {
        this.selected = this.selected.filter(s => s.id !== id);
        this.renderChips();
    }

    clear() {
        this.selected = [];
        this.renderChips();
    }

    renderChips() {
        this.chips.replaceChildren(...(this.selected.length
            ? this.selected.map(item => el('span', { className: 'chip' }, item.label,
                el('button', { type: 'button', title: `Ta bort ${item.label}`, 'aria-label': `Ta bort ${item.label}`,
                    onclick: () => this.remove(item.id) }, '×')))
            : [el('small', {}, 'Hela Sverige')]));
    }

    municipalities() { return this.selected.filter(s => s.type === 'municipality').map(s => s.id); }
    regionIds() { return this.selected.filter(s => s.type === 'region').map(s => s.id); }
}

async function setupSearchOptions() {
    try {
        const options = await loadSearchOptions();
        Object.values(pickers).forEach(picker => picker.setOptions(options.regions));
        checkboxList($('worktime-options'), 'worktimeExtent', options.worktimeExtents);
        checkboxList($('employment-options'), 'employmentType', options.employmentTypes);
    } catch {
        Object.values(pickers).forEach(picker => picker.showError());
        $('worktime-options').replaceChildren(el('small', {}, 'Kunde inte hämtas.'));
        $('employment-options').replaceChildren(el('small', {}, 'Kunde inte hämtas.'));
    }
}

// ===========================================================================
// Vyer och flikar
// ===========================================================================

function showLogin() {
    $('app-view').hidden = true;
    $('login-view').hidden = false;
    $('login-email').focus();
}

async function showApp() {
    const me = await api('/api/me');
    $('user-email').textContent = me.email;
    $('login-view').hidden = true;
    $('app-view').hidden = false;
    setupSearchOptions();
    openTab('applications');
}

const tabLoaders = {
    'applications': loadApplications,
    'search': async () => {},
    'entry-level': loadProfiles,
    'saved-searches': loadSavedSearches,
    'report': loadReport,
    'profile': loadSkills,
};

function openTab(name) {
    document.querySelectorAll('.tab').forEach(tab => {
        const active = tab.dataset.tab === name;
        tab.classList.toggle('active', active);
        tab.setAttribute('aria-selected', String(active));
    });
    document.querySelectorAll('.tab-panel').forEach(panel => { panel.hidden = panel.id !== `tab-${name}`; });
    setStatus('Klar');
    withFeedback(null, tabLoaders[name]);
}

// ===========================================================================
// Mina jobb
// ===========================================================================

async function loadApplications() {
    const status = $('status-filter').value;
    const query = status ? `?status=${encodeURIComponent(status)}` : '';
    const applications = await api(`/api/applications${query}`);
    const applied = applications.filter(a => a.appliedAt).length;
    $('applications-count').textContent = `${applications.length} jobb, varav ${applied} sökta`;
    setList($('application-list'),
        applications.map(renderApplication),
        'Inga jobb här ännu. Lägg till ett ovan, eller spara annonser från Sök jobb.');
}

function renderApplication(application) {
    const item = el('div', { className: 'item' });

    const dateInput = el('input', {
        type: 'date', value: application.appliedAt || '', max: today(),
        'aria-label': 'Datum då jobbet söktes',
        onchange: event => withFeedback(event.target, async () => {
            if (!event.target.value) return;
            await api(`/api/applications/${application.id}/applied-date`, {
                method: 'PATCH', body: { appliedAt: event.target.value },
            });
            toast('Sökdatum ändrat');
        }),
    });
    const dateLabel = el('label', {}, 'Sökt datum', dateInput);
    dateLabel.hidden = !application.appliedAt;

    const statusSelect = el('select', {
        'aria-label': 'Status',
        onchange: event => withFeedback(event.target, async () => {
            const updated = await api(`/api/applications/${application.id}/status`, {
                method: 'PATCH', body: { status: event.target.value },
            });
            item.replaceWith(renderApplication(updated));
            toast(updated.appliedAt && !application.appliedAt
                ? `Markerat som sökt ${formatDate(updated.appliedAt)} – syns i aktivitetsrapporten`
                : 'Status uppdaterad');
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

    item.append(
        el('div', { className: 'item-main' },
            el('div', { className: 'item-title' }, application.title),
            el('div', { className: 'item-meta' }, joinMeta(application.company, application.location)),
            el('div', { className: 'item-dates' }, joinMeta(
                application.appliedAt && `Sökt ${formatDate(application.appliedAt)}`,
                application.deadline && `Sista ansökningsdag ${formatDate(application.deadline)}`)),
            el('div', { className: 'badges' },
                el('span', { className: `badge status-${application.status}` }, STATUS_LABELS[application.status]),
                el('span', { className: 'badge' }, SOURCE_LABELS[application.source] || application.source),
                externalLink(application.url)),
            application.notes && el('div', { className: 'item-notes' }, application.notes)),
        el('div', { className: 'item-actions' }, statusSelect, dateLabel, deleteButton));
    return item;
}

// ===========================================================================
// Spara annons (delas av sökning, bredare sökning och bevakningar)
// ===========================================================================

function importButton(ad) {
    if (ad.alreadyImported) {
        return el('span', { className: 'badge good' }, '✓ Sparad i Mina jobb');
    }
    return el('button', {
        className: 'small',
        onclick: event => withFeedback(event.target, async () => {
            await api(`/api/platsbanken/ads/${encodeURIComponent(ad.id)}/import`, { method: 'POST' });
            event.target.replaceWith(el('span', { className: 'badge good' }, '✓ Sparad i Mina jobb'));
            toast('Sparad under Mina jobb. Ändra status till "Sökt" när du har skickat ansökan.');
        }),
    }, 'Spara jobbet');
}

function requirementBadges(ad) {
    return [
        ad.drivingLicenseRequired === true && el('span', { className: 'badge bad' }, 'Körkort krävs'),
        ad.drivingLicenseRequired === false && el('span', { className: 'badge good' }, 'Inget körkort krävs'),
        ad.experienceRequired === true && el('span', { className: 'badge warn' }, 'Erfarenhet krävs'),
        ad.experienceRequired === false && el('span', { className: 'badge good' }, 'Ingen erfarenhet krävs'),
    ];
}

// ===========================================================================
// Sök jobb
// ===========================================================================

let searchOffset = 0;

/** Läser filtren i formuläret till URL-parametrar som API:et förstår. */
function searchParams(form) {
    const params = new URLSearchParams();
    const q = form.q.value.trim();
    if (q) params.set('q', q);
    pickers.search.municipalities().forEach(id => params.append('municipality', id));
    pickers.search.regionIds().forEach(id => params.append('region', id));
    for (const name of ['noDrivingLicense', 'noExperience', 'remoteOnly', 'traineeOnly']) {
        if (form[name].checked) params.set(name, 'true');
    }
    form.querySelectorAll('input[name="worktimeExtent"]:checked').forEach(c => params.append('worktimeExtent', c.value));
    form.querySelectorAll('input[name="employmentType"]:checked').forEach(c => params.append('employmentType', c.value));
    if (form.publishedWithinDays.value) params.set('publishedWithinDays', form.publishedWithinDays.value);
    if ($('sort-order').value) params.set('sort', $('sort-order').value);
    return params;
}

async function search(offset = 0) {
    const form = $('search-form');
    const params = searchParams(form);
    params.set('limit', String(PAGE_SIZE));
    params.set('offset', String(offset));

    setStatus('Söker på Platsbanken…');
    const result = await api(`/api/platsbanken/search?${params}`);
    searchOffset = offset;

    const total = result.total;
    const from = total === 0 ? 0 : offset + 1;
    const to = offset + result.ads.length;
    $('search-summary').textContent = `${total.toLocaleString('sv-SE')} annonser – visar ${from}–${to}`;
    setList($('search-results'), result.ads.map(renderSearchAd),
        'Inga annonser matchade. Prova att ta bort något filter.');

    const lastReachable = Math.min(total, MAX_OFFSET + PAGE_SIZE);
    $('search-pager').hidden = total <= PAGE_SIZE;
    $('prev-page').disabled = offset === 0;
    $('next-page').disabled = offset + PAGE_SIZE >= lastReachable || offset + PAGE_SIZE > MAX_OFFSET;
    $('page-info').textContent = `Sida ${Math.floor(offset / PAGE_SIZE) + 1} av ${Math.max(1, Math.ceil(lastReachable / PAGE_SIZE))}`;
    setStatus(`${total.toLocaleString('sv-SE')} annonser hittades`);
    $('search-results').scrollTop = 0;
}

function renderSearchAd(ad) {
    return el('div', { className: 'item' },
        el('div', { className: 'item-main' },
            el('div', { className: 'item-title' }, ad.title),
            el('div', { className: 'item-meta' }, joinMeta(ad.employer, joinMeta(ad.location, ad.region))),
            el('div', { className: 'item-dates' }, joinMeta(
                ad.published && `Publicerad ${formatPublished(ad.published)}`,
                ad.deadline && `Sista ansökningsdag ${formatDate(ad.deadline)}`)),
            el('div', { className: 'badges' },
                isFresh(ad.published) && el('span', { className: 'badge new' }, 'NY'),
                ad.matchScore !== null && ad.matchScore !== undefined &&
                    el('span', { className: 'badge score', title: (ad.matchedSkills || []).join(', ') },
                        `Matchning ${ad.matchScore} %`),
                ad.scope && el('span', { className: 'badge' }, ad.scope),
                ad.employmentType && el('span', { className: 'badge' }, ad.employmentType),
                requirementBadges(ad),
                ad.occupation && el('span', { className: 'badge' }, ad.occupation))),
        el('div', { className: 'item-actions' }, importButton(ad), externalLink(ad.url)));
}

function clearFilters() {
    const form = $('search-form');
    form.reset();
    $('sort-order').value = '';
    pickers.search.clear();
}

/** Sparar de nuvarande filtren som en bevakning. */
async function saveAsWatch(button) {
    const form = $('search-form');
    const body = {
        query: form.q.value.trim() || null,
        municipalities: pickers.search.municipalities(),
        regions: pickers.search.regionIds(),
        worktimeExtents: [...form.querySelectorAll('input[name="worktimeExtent"]:checked')].map(c => c.value),
        employmentTypes: [...form.querySelectorAll('input[name="employmentType"]:checked')].map(c => c.value),
        noDrivingLicense: form.noDrivingLicense.checked,
        noExperience: form.noExperience.checked,
        remoteOnly: form.remoteOnly.checked,
        traineeOnly: form.traineeOnly.checked,
    };
    const hasCondition = body.query || body.municipalities.length || body.regions.length
        || body.worktimeExtents.length || body.employmentTypes.length
        || body.noDrivingLicense || body.noExperience || body.remoteOnly || body.traineeOnly;
    if (!hasCondition) {
        toast('Välj ett sökord eller minst ett filter först.', true);
        return;
    }
    const suggestion = [body.query, ...pickers.search.selected.map(s => s.label)].filter(Boolean).join(', ');
    const name = prompt('Vad ska bevakningen heta?', suggestion.slice(0, 100) || 'Min bevakning');
    if (!name || !name.trim()) return;

    await withFeedback(button, async () => {
        await api('/api/saved-searches', { method: 'POST', body: { ...body, name: name.trim().slice(0, 100) } });
        toast(`Bevakningen "${name.trim()}" är sparad. Den körs automatiskt varje morgon.`);
    });
}

// ===========================================================================
// Bredare sökning
// ===========================================================================

let profilesLoaded = false;

async function loadProfiles() {
    if (profilesLoaded) return;
    const profiles = await api('/api/platsbanken/entry-level/profiles');
    $('profile-buttons').replaceChildren(...profiles.map(profile =>
        el('button', {
            title: profile.description,
            onclick: event => {
                $('profile-buttons').querySelectorAll('button').forEach(b => b.classList.remove('pressed'));
                event.target.classList.add('pressed');
                withFeedback(event.target, () => searchEntryLevel(profile));
            },
        }, profile.label)));
    profilesLoaded = true;
}

async function searchEntryLevel(profile) {
    const summary = $('entry-level-summary');
    summary.textContent = `Hämtar ${profile.label.toLowerCase()}… (kan ta några sekunder)`;
    setStatus('Går igenom Platsbankens flöde…');

    const params = new URLSearchParams({ profile: profile.id, limit: '30' });
    pickers.entry.municipalities().forEach(id => params.append('municipality', id));
    pickers.entry.regionIds().forEach(id => params.append('region', id));
    const result = await api(`/api/platsbanken/entry-level?${params}`);

    const excluded = Object.entries(result.excluded || {})
        .map(([reason, count]) => `${count} ${EXCLUSION_LABELS[reason] || reason}`);
    summary.textContent = `${profile.label}: ${result.ads.length} annonser av ${result.scanned} genomgångna.`
        + (excluded.length ? ` Bortsorterade: ${excluded.join(', ')}.` : '');
    setStatus('Klar');

    setList($('entry-level-results'), result.ads.map(renderEntryLevelAd),
        'Inga annonser passade filtren just nu. Prova en annan ort eller typ av jobb.');
}

function renderEntryLevelAd(ad) {
    return el('div', { className: 'item' },
        el('div', { className: 'item-main' },
            el('div', { className: 'item-title' }, ad.title),
            el('div', { className: 'item-meta' }, joinMeta(ad.employer, ad.location)),
            el('div', { className: 'item-dates' }, joinMeta(
                ad.published && `Publicerad ${formatPublished(ad.published)}`,
                ad.deadline && `Sista ansökningsdag ${formatDate(ad.deadline)}`)),
            el('div', { className: 'badges' },
                isFresh(ad.published) && el('span', { className: 'badge new' }, 'NY'),
                ad.scope && el('span', { className: 'badge' }, ad.scope),
                ad.employmentType && el('span', { className: 'badge' }, ad.employmentType),
                ad.occupation && el('span', { className: 'badge' }, ad.occupation),
                (ad.warnings || []).map(warning =>
                    el('span', { className: 'badge warn' }, WARNING_LABELS[warning] || warning)))),
        el('div', { className: 'item-actions' }, importButton(ad), externalLink(ad.url)));
}

// ===========================================================================
// Bevakningar
// ===========================================================================

async function loadSavedSearches() {
    try { await loadSearchOptions(); } catch { /* namnen på orter visas då som id:n */ }
    const searches = await api('/api/saved-searches');
    setList($('saved-search-list'), searches.map(renderSavedSearch), 'Inga bevakningar ännu.');
}

function describeSavedSearch(s) {
    const name = id => labels.get(id) || id;
    return joinMeta(
        s.query && `"${s.query}"`,
        [...s.municipalities, ...s.regions].map(name).join(', ') || 'Hela Sverige',
        [...s.worktimeExtents, ...s.employmentTypes].map(name).join(', '),
        s.noDrivingLicense && 'inget körkort',
        s.noExperience && 'ingen erfarenhet',
        s.remoteOnly && 'distans',
        s.traineeOnly && 'trainee');
}

function renderSavedSearch(savedSearch) {
    const hitsContainer = el('div', { className: 'list-view', hidden: true, style: 'margin-top: 8px' });

    async function showHits() {
        const hits = await api(`/api/saved-searches/${savedSearch.id}/hits`);
        setList(hitsContainer, hits.map(hit => el('div', { className: 'item' },
            el('div', { className: 'item-main' },
                el('div', { className: 'item-title' }, hit.title),
                el('div', { className: 'item-meta' }, joinMeta(hit.employer, hit.location)),
                el('div', { className: 'item-dates' }, joinMeta(
                    hit.published && `Publicerad ${formatPublished(hit.published)}`,
                    `Hittad ${formatDate(hit.foundAt)}`,
                    hit.deadline && `Sista ansökningsdag ${formatDate(hit.deadline)}`)),
                !hit.seen && el('div', { className: 'badges' }, el('span', { className: 'badge new' }, 'NY'))),
            el('div', { className: 'item-actions' },
                importButton({ id: hit.adId, alreadyImported: false }), externalLink(hit.url)))),
            'Inga träffar ännu. Klicka på "Kör nu".');
        hitsContainer.hidden = false;
    }

    const actions = el('div', { className: 'item-actions' },
        el('button', {
            className: 'small',
            onclick: event => withFeedback(event.target, async () => {
                setStatus('Kör bevakningen…');
                const result = await api(`/api/saved-searches/${savedSearch.id}/run`, { method: 'POST' });
                toast(result.newHits === 1 ? '1 ny annons' : `${result.newHits} nya annonser`);
                await loadSavedSearches();
                setStatus('Klar');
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
        el('div', { style: 'display: flex; gap: 12px; flex-wrap: wrap' },
            el('div', { className: 'item-main' },
                el('div', { className: 'item-title' }, savedSearch.name),
                el('div', { className: 'item-meta' }, describeSavedSearch(savedSearch)),
                el('div', { className: 'item-dates' },
                    savedSearch.lastRunAt ? `Senast körd ${formatDate(savedSearch.lastRunAt)}` : 'Inte körd än'),
                savedSearch.unseenHits > 0 && el('div', { className: 'badges' },
                    el('span', { className: 'badge new' }, `${savedSearch.unseenHits} nya`))),
            actions),
        hitsContainer);
}

// ===========================================================================
// Aktivitetsrapport
// ===========================================================================

let currentReport = null;

function currentMonth() {
    return today().slice(0, 7);
}

async function loadReport() {
    const input = $('report-month');
    if (!input.value) input.value = currentMonth();
    input.max = currentMonth();

    const report = await api(`/api/reports/activity?month=${encodeURIComponent(input.value)}`);
    currentReport = report;
    const monthName = parseDate(`${report.month}-01`).toLocaleDateString('sv-SE', { month: 'long', year: 'numeric' });
    const period = `${parseDate(report.submitFrom).getDate()}–${formatDate(report.submitTo)}`;

    const stat = (value, label) => el('div', { className: 'stat' },
        el('div', { className: 'stat-value' }, value), el('div', { className: 'stat-label' }, label));
    $('report-summary').replaceChildren(
        stat(report.total, `sökta jobb i ${monthName}`),
        stat(report.advertisedCount, 'annonserade jobb'),
        stat(report.spontaneousCount, 'spontanansökningar'),
        stat(period, 'då rapporten lämnas in'));

    const tbody = $('report-table').querySelector('tbody');
    tbody.replaceChildren(...(report.rows.length
        ? report.rows.map(row => {
            const href = safeUrl(row.url);
            return el('tr', {},
                el('td', { style: 'white-space: nowrap' }, row.appliedAt),
                el('td', {}, href ? el('a', { href, target: '_blank', rel: 'noopener noreferrer' }, row.title) : row.title),
                el('td', {}, row.company),
                el('td', {}, row.location || '–'),
                el('td', {}, row.spontaneous ? 'Spontanansökan' : 'Annonserat jobb'),
                el('td', {}, STATUS_LABELS[row.status] || row.status));
        })
        : [el('tr', {}, el('td', { colspan: '6', className: 'empty' },
            'Inga sökta jobb den här månaden. Markera jobb som "Sökt" under Mina jobb så hamnar de här.'))]));
}

function reportAsText(report) {
    return report.rows.map(row => [
        row.appliedAt,
        row.title,
        row.company,
        row.location || '',
        row.spontaneous ? 'Spontanansökan' : 'Annonserat jobb',
    ].join(' – ')).join('\n');
}

async function copyReport(button) {
    if (!currentReport || currentReport.rows.length === 0) {
        toast('Det finns inget att kopiera för den här månaden.', true);
        return;
    }
    const text = reportAsText(currentReport);
    try {
        await navigator.clipboard.writeText(text);
        toast(`${currentReport.rows.length} rader kopierade. Klistra in där du behöver dem.`);
    } catch {
        // Urklipp kan vara blockerat – visa texten så att den kan markeras och kopieras för hand
        const area = el('textarea', { rows: '8', readonly: true, style: 'margin-top: 8px' });
        area.value = text;
        button.closest('.tab-panel').append(area);
        area.select();
        toast('Markera texten och tryck Ctrl+C för att kopiera.');
    }
}

async function downloadReportCsv() {
    const month = $('report-month').value || currentMonth();
    const blob = await api(`/api/reports/activity/csv?month=${encodeURIComponent(month)}`, { as: 'blob' });
    downloadBlob(blob, `sokta-jobb-${month}.csv`);
}

// ===========================================================================
// Profil
// ===========================================================================

async function loadSkills() {
    const result = await api('/api/me/skills');
    document.querySelector('#skills-form textarea').value = result.skills.join('\n');
}

async function exportData() {
    const data = await api('/api/me/export');
    downloadBlob(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }), 'jobtracker-export.json');
}

// ===========================================================================
// Koppla ihop knappar och formulär
// ===========================================================================

function loginErrorText(error) {
    if (error.status === 401) return 'Fel e-post eller lösenord.';
    if (error.status === 429) return 'För många misslyckade försök. Vänta en kvart och försök igen.';
    return error.message;
}

function setupLogin() {
    const loginMessage = $('login-message');

    $('login-form').addEventListener('submit', async event => {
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

    $('register-form').addEventListener('submit', async event => {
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
                : error.status === 409 ? 'Det finns redan ett konto med den e-postadressen.' : error.message;
        }
    });

    $('logout-button').addEventListener('click', () => logout());
}

function setupApplications() {
    const statusFilter = $('status-filter');
    Object.entries(STATUS_LABELS).forEach(([value, label]) => statusFilter.append(el('option', { value }, label)));
    statusFilter.addEventListener('change', () => withFeedback(null, loadApplications));

    const form = $('application-form');
    form.appliedAt.value = today();
    form.appliedAt.max = today();
    form.applied.addEventListener('change', () => { form.appliedAt.disabled = !form.applied.checked; });

    form.addEventListener('submit', event => {
        event.preventDefault();
        withFeedback(form.querySelector('button[type="submit"]'), async () => {
            const applied = form.applied.checked;
            await api('/api/applications', {
                method: 'POST',
                body: {
                    title: form.title.value,
                    company: form.company.value,
                    location: form.location.value || null,
                    url: form.url.value || null,
                    deadline: form.deadline.value || null,
                    notes: form.notes.value || null,
                    status: applied ? 'APPLIED' : null,
                    appliedAt: applied ? (form.appliedAt.value || null) : null,
                    spontaneous: form.spontaneous.checked,
                },
            });
            form.reset();
            form.appliedAt.value = today();
            form.appliedAt.disabled = false;
            toast(applied ? 'Jobbet är loggat som sökt' : 'Jobbet är sparat');
            await loadApplications();
        });
    });
}

function setupSearch() {
    $('search-form').addEventListener('submit', event => {
        event.preventDefault();
        withFeedback(event.target.querySelector('button[type="submit"]'), () => search(0));
    });
    $('sort-order').addEventListener('change', () => withFeedback(null, () => search(0)));
    $('clear-filters').addEventListener('click', clearFilters);
    $('save-as-watch').addEventListener('click', event => saveAsWatch(event.target));
    $('prev-page').addEventListener('click', event =>
        withFeedback(event.target, () => search(Math.max(0, searchOffset - PAGE_SIZE))));
    $('next-page').addEventListener('click', event =>
        withFeedback(event.target, () => search(searchOffset + PAGE_SIZE)));
}

function setupSavedSearches() {
    $('saved-search-form').addEventListener('submit', event => {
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
}

function setupReport() {
    $('report-month').addEventListener('change', () => withFeedback(null, loadReport));
    $('report-csv').addEventListener('click', event => withFeedback(event.target, downloadReportCsv));
    $('report-copy').addEventListener('click', event => copyReport(event.target));
    $('report-print').addEventListener('click', () => window.print());
}

function setupProfile() {
    $('skills-form').addEventListener('submit', event => {
        event.preventDefault();
        const skills = event.target.skills.value.split(/[\n,]/).map(skill => skill.trim()).filter(Boolean);
        withFeedback(event.target.querySelector('button'), async () => {
            const result = await api('/api/me/skills', { method: 'PUT', body: { skills } });
            event.target.skills.value = result.skills.join('\n');
            toast('Färdigheter sparade');
        });
    });

    $('export-button').addEventListener('click', event => withFeedback(event.target, exportData));

    $('delete-account-form').addEventListener('submit', event => {
        event.preventDefault();
        if (!confirm('Är du säker? Kontot och all data raderas för gott.')) return;
        const form = event.target;
        withFeedback(form.querySelector('button'), async () => {
            await api('/api/me', { method: 'DELETE', body: { password: form.password.value } });
            tokens.clear();
            showLogin();
            $('login-message').textContent = 'Kontot är raderat.';
            $('login-message').classList.add('ok');
        });
    });
}

function startClock() {
    const tick = () => {
        $('clock').textContent = new Date().toLocaleTimeString('sv-SE', { hour: '2-digit', minute: '2-digit' });
    };
    tick();
    setInterval(tick, 15_000);
}

// ===========================================================================
// Start
// ===========================================================================

document.addEventListener('DOMContentLoaded', async () => {
    document.querySelectorAll('.location-picker').forEach(container => {
        pickers[container.dataset.picker] = new LocationPicker(container);
    });
    document.querySelectorAll('.tab').forEach(tab => tab.addEventListener('click', () => openTab(tab.dataset.tab)));
    $('toast').addEventListener('click', () => { $('toast').hidden = true; });

    setupLogin();
    setupApplications();
    setupSearch();
    setupSavedSearches();
    setupReport();
    setupProfile();
    startClock();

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
