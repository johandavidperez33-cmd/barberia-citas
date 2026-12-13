// ==========================================
// 💈 Bot de WhatsApp de la barbería (aparte de Asuna)
// Maneja 5 mensajes:
//   1-3) Cita agendada, recordatorio y cancelada → los pide la app (ruta /mensaje).
//   4-5) Precios y horarios → responde solo cuando un cliente escribe al privado (cada una se puede apagar).
// No hace nada más: no tiene comandos ni lee grupos.
//
// Rutas (todas con el encabezado  Authorization: Bearer <CLAVE>):
//   POST /codigo   {"numero":"573001234567"} → código para vincular el WhatsApp de la barbería
//   GET  /estado                               → {"conectado":true,"numero":"57..."}
//   POST /mensaje  {"numero":"57...","texto":"..."} → manda el mensaje
//   GET  /chats                                → chats privados recientes (para elegir cliente en la app)
//   POST /textos   {"precios":"...","horarios":"...","preciosActivo":true,"horariosActivo":true} → respuestas automáticas
//
// Se configura con variables: CLAVE (obligatoria) y PUERTO (por defecto 8100).
// ==========================================
const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const pino = require('pino');
const { default: makeWASocket, useMultiFileAuthState, DisconnectReason, fetchLatestWaWebVersion } = require('@whiskeysockets/baileys');

const CLAVE = String(process.env.CLAVE || '');
const PUERTO = parseInt(process.env.PUERTO, 10) || 8100;
const CARPETA = path.join(__dirname, 'sesion');
const ARCHIVO_TEXTOS = path.join(__dirname, 'textos.json');

// ---------- Respuestas automáticas (se cambian desde ⚙️ en la app) ----------
const TEXTOS_BASE = {
    precios: '💈 *Precios*\n• Corte: $15.000\n• Barba: $8.000\n• Corte + barba: $20.000\n• Cejas: $5.000',
    horarios: '🕒 *Horarios*\nLunes a sábado: 9:00 a.m. – 8:00 p.m.\nDomingos: 9:00 a.m. – 2:00 p.m.',
    preciosActivo: true,
    horariosActivo: true,
};
let textos = { ...TEXTOS_BASE };
try { textos = { ...TEXTOS_BASE, ...JSON.parse(fs.readFileSync(ARCHIVO_TEXTOS, 'utf8')) }; delete textos.saludo; } catch { /* usa los de base */ }

// Palabras que activan cada respuesta (sin tildes, en minúscula)
const PALABRAS = {
    precios: /\b(precio|precios|cuanto|valor|cuesta|cobran|tarifa|servicios)\b/,
    horarios: /\b(horario|horarios|abren|cierran|atienden|abierto|hora de atencion)\b/,
};
// ---------- Chats recientes (para que la app elija al cliente sin escribir el número) ----------
const ARCHIVO_CHATS = path.join(__dirname, 'chats.json');
let chats = {};
try { chats = JSON.parse(fs.readFileSync(ARCHIVO_CHATS, 'utf8')) || {}; } catch { chats = {}; }
let guardarChatsPronto = null;

// 📇 Nombres con los que la barbería tiene guardados sus contactos en WhatsApp (jid → nombre)
const ARCHIVO_CONTACTOS = path.join(__dirname, 'contactos.json');
let contactos = {};
try { contactos = JSON.parse(fs.readFileSync(ARCHIVO_CONTACTOS, 'utf8')) || {}; } catch { contactos = {}; }
let guardarContactosPronto = null;
function anotarContactos(lista) {
    let cambio = false;
    for (const c of lista || []) {
        const nombre = c?.name; // "name" = nombre guardado en la agenda (notify es el que se puso la persona)
        if (!nombre) continue;
        for (const j of [c.id, c.lid, c.phoneNumber, c.jid]) {
            if (typeof j === 'string' && /@(s\.whatsapp\.net|lid)$/.test(j) && contactos[j] !== nombre) { contactos[j] = nombre; cambio = true; }
        }
    }
    if (!cambio) return;
    clearTimeout(guardarContactosPronto);
    guardarContactosPronto = setTimeout(() => fs.writeFile(ARCHIVO_CONTACTOS, JSON.stringify(contactos), () => {}), 3000);
}
let ultimaAgenda = 0;
let errorAgenda = 'todavía no se ha leído';
const esChatPrivado = jid => /@(s\.whatsapp\.net|lid)$/.test(jid || '');
// ¿Es el número de la propia barbería? (sus otros dispositivos mandan avisos internos que no son chats)
const esMiMismo = jid => {
    const u = sock?.user; if (!u || !jid) return false;
    const base = j => String(j || '').split(':')[0].split('@')[0];
    return [u.id, u.lid].some(j => j && base(j) === base(jid));
};
function anotarChat(m) {
    const jid = m.key?.remoteJid || '';
    if (!/@(s\.whatsapp\.net|lid)$/.test(jid)) return;
    // Número real: si WhatsApp manda un "lid" (id oculto), el número viene aparte en remoteJidAlt
    const alt = [jid, m.key?.remoteJidAlt, m.key?.senderPn].find(j => /@s\.whatsapp\.net$/.test(j || '')) || '';
    const numero = soloDigitos(alt.split('@')[0]);
    const previo = chats[jid] || {};
    // Solo mensajes de verdad: los avisos internos de WhatsApp (sin texto ni foto/audio…) no cuentan como chat
    const tipos = Object.keys(m.message || {}).filter(k => !/^(protocolMessage|senderKeyDistributionMessage|reactionMessage|messageContextInfo|pollUpdateMessage|keepInChatMessage)$/.test(k));
    if (!tipos.length) return;
    if (esMiMismo(jid)) return; // el propio WhatsApp de la barbería
    const texto = m.message?.conversation || m.message?.extendedTextMessage?.text
        || (m.message?.imageMessage && '📷 Foto') || (m.message?.audioMessage && '🎤 Audio')
        || (m.message?.videoMessage && '🎥 Video') || (m.message?.stickerMessage && 'Sticker') || previo.texto || '';
    chats[jid] = {
        jid, numero: numero || previo.numero || '',
        nombre: (!m.key?.fromMe && m.pushName) || previo.nombre || '',
        texto: String(texto).slice(0, 80),
        ts: Number(m.messageTimestamp) * 1000 || Date.now(),
    };
    const lista = Object.values(chats).sort((a, b) => b.ts - a.ts);
    if (lista.length > 80) chats = Object.fromEntries(lista.slice(0, 80).map(c => [c.jid, c]));
    clearTimeout(guardarChatsPronto);
    guardarChatsPronto = setTimeout(() => fs.writeFile(ARCHIVO_CHATS, JSON.stringify(chats), () => {}), 3000);
}

const ultima = new Map(); // `${chat}:${tipo}` → cuándo se respondió (para no repetir)
const ESPERA = { precios: 2 * 60 * 1000, horarios: 2 * 60 * 1000 };
const normalizar = (t) => String(t || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');

async function responder(m) {
    const chat = m.key?.remoteJid || '';
    if (m.key?.fromMe || !/@(s\.whatsapp\.net|lid)$/.test(chat)) return; // solo privados de clientes
    const texto = normalizar(m.message?.conversation || m.message?.extendedTextMessage?.text || '');
    if (!texto) return;
    const tipo = ['precios', 'horarios'].find(t => textos[`${t}Activo`] !== false && PALABRAS[t].test(texto));
    if (!tipo) return;
    const clave = `${chat}:${tipo}`;
    if (Date.now() - (ultima.get(clave) || 0) < ESPERA[tipo]) return;
    ultima.set(clave, Date.now());
    if (ultima.size > 5000) ultima.clear();
    await sock.sendMessage(chat, { text: textos[tipo] }, { quoted: m });
}
if (CLAVE.length < 12) { console.error('❌ Falta la variable CLAVE (mínimo 12 caracteres).'); process.exit(1); }

let sock = null;
let conectado = false;
let reintento = null;

const vinculado = () => !!(sock?.authState?.creds?.registered || sock?.authState?.creds?.me?.id);
const soloDigitos = (t) => String(t || '').replace(/[^0-9]/g, '');

async function conectar() {
    clearTimeout(reintento);
    const { state, saveCreds } = await useMultiFileAuthState(CARPETA);
    let version;
    try { ({ version } = await fetchLatestWaWebVersion()); } catch { version = undefined; }
    const s = makeWASocket({
        version,
        auth: state,
        logger: pino({ level: 'silent' }),
        browser: ['Windows', 'Chrome', '120.0.0'],
        printQRInTerminal: false,
        markOnlineOnConnect: false,
        syncFullHistory: false,
        qrTimeout: 60 * 1000,
        // Menos RAM: no guarda historial ni pide vistas previas de links
        shouldSyncHistoryMessage: () => false,
        generateHighQualityLinkPreview: false,
        emitOwnEvents: false,
    });
    sock = s;
    s.ev.on('creds.update', saveCreds);
    s.ev.on('connection.update', ({ connection, lastDisconnect }) => {
        if (s !== sock) return; // conexión vieja
        if (connection === 'open') {
            conectado = true;
            console.log(`✅ WhatsApp de la barbería conectado: ${soloDigitos(s.user?.id?.split(':')[0])}`);
            // 📇 Pide a WhatsApp la agenda de contactos (nombres guardados). Máx. 1 vez cada 6 horas.
            setTimeout(async () => {
                if (s !== sock || Date.now() - ultimaAgenda < 6 * 60 * 60 * 1000) return;
                ultimaAgenda = Date.now();
                try {
                    // Se borra la versión guardada para que WhatsApp mande la agenda COMPLETA (no solo cambios nuevos)
                    await state.keys.set({ 'app-state-sync-version': { critical_unblock_low: null } });
                    await s.resyncAppState(['critical_unblock_low'], true);
                    errorAgenda = Object.keys(contactos).length ? '' : 'WhatsApp no mandó nombres'; console.log(`📇 Contactos con nombre: ${Object.keys(contactos).length}`); }
                catch (e) { errorAgenda = e.message; console.error('No se pudo leer la agenda:', e.message); ultimaAgenda = 0; }
            }, 8000);
        }
        if (connection === 'close') {
            conectado = false;
            const codigo = lastDisconnect?.error?.output?.statusCode;
            if (codigo === DisconnectReason.loggedOut) {
                // Lo desvincularon desde el celular: se borra la sesión y queda listo para un código nuevo
                console.log('⚠️ Se cerró la sesión desde el celular. Pide un código nuevo desde la app.');
                fs.rmSync(CARPETA, { recursive: true, force: true });
            }
            reintento = setTimeout(() => conectar().catch(e => console.error('Error al conectar:', e.message)), 5000);
        }
    });
    // Respuestas automáticas: precios y horarios (solo mensajes nuevos)
    s.ev.on('messages.upsert', ({ messages, type }) => {
        if (s !== sock) return;
        for (const m of messages) {
            try { anotarChat(m); } catch {}
            if (type === 'notify') responder(m).catch(() => {});
        }
    });
    // Al vincular, WhatsApp manda los chats recientes: se anotan para la lista de la app
    s.ev.on('messaging-history.set', ({ messages, contacts }) => {
        for (const m of messages || []) { try { anotarChat(m); } catch {} }
        try { anotarContactos(contacts); } catch {}
    });
    // Nombres de la agenda de WhatsApp (llegan al conectar y cuando cambian)
    s.ev.on('contacts.upsert', l => { try { anotarContactos(l); } catch {} });
    s.ev.on('contacts.update', l => { try { anotarContactos(l); } catch {} });
}

async function pedirCodigo(numero) {
    const n = soloDigitos(numero);
    if (n.length < 10 || n.length > 15) throw new Error('Escribe el número con código de país, sin + ni espacios. Ej: 573001234567');
    if (vinculado()) throw new Error('Ya hay un WhatsApp vinculado. Para cambiarlo, desvincúlalo desde el celular primero.');
    if (!sock) await conectar();
    await new Promise(r => setTimeout(r, 3000)); // dar tiempo a que abra la conexión con WhatsApp
    let codigo = await sock.requestPairingCode(n);
    if (!codigo) throw new Error('WhatsApp no devolvió un código. Intenta de nuevo.');
    return codigo.match(/.{1,4}/g)?.join('-') || codigo;
}

async function mandar(numero, texto) {
    // Puede venir un número o un chat completo (ej: "123@lid" elegido desde la lista de chats)
    const destino = /@(s\.whatsapp\.net|lid)$/.test(String(numero || '')) ? String(numero) : `${soloDigitos(numero)}@s.whatsapp.net`;
    if (soloDigitos(destino.split('@')[0]).length < 7) throw new Error('Número no válido.');
    if (!conectado || !sock) throw new Error('El WhatsApp de la barbería no está conectado.');
    await sock.sendMessage(destino, { text: String(texto || '').slice(0, 4000) });
}

// ---------- Servidor web para la app ----------
const claveOk = (req) => {
    const t = Buffer.from(String(req.headers.authorization || '').replace(/^Bearer\s+/i, ''));
    const c = Buffer.from(CLAVE);
    return t.length === c.length && crypto.timingSafeEqual(t, c);
};
const json = (res, codigo, datos) => { res.writeHead(codigo, { 'Content-Type': 'application/json; charset=utf-8' }); res.end(JSON.stringify(datos)); };
const leerCuerpo = (req) => new Promise((ok) => {
    let d = '';
    req.on('data', (c) => { d += c; if (d.length > 10000) req.destroy(); });
    req.on('end', () => { try { ok(JSON.parse(d || '{}')); } catch { ok({}); } });
});

const fallos = new Map(); // intentos con clave mala por IP (freno contra adivinar la clave)
http.createServer(async (req, res) => {
    const ip = req.socket.remoteAddress || '';
    const f = fallos.get(ip) || { n: 0, hasta: 0 };
    if (Date.now() < f.hasta) return json(res, 429, { error: 'Demasiados intentos. Espera un minuto.' });
    if (!claveOk(req)) {
        f.n++; if (f.n >= 5) { f.hasta = Date.now() + 60000; f.n = 0; }
        fallos.set(ip, f);
        return json(res, 401, { error: 'Clave incorrecta.' });
    }
    fallos.delete(ip);
    const ruta = new URL(req.url, 'http://local').pathname;
    try {
        if (req.method === 'GET' && ruta === '/estado') {
            return json(res, 200, { conectado, numero: conectado ? soloDigitos(sock?.user?.id?.split(':')[0]) : '', contactos: Object.keys(contactos).length, agenda: errorAgenda });
        }
        if (req.method === 'POST' && ruta === '/codigo') {
            const { numero } = await leerCuerpo(req);
            return json(res, 200, { ok: true, codigo: await pedirCodigo(numero) });
        }
        if (req.method === 'POST' && ruta === '/mensaje') {
            const { numero, texto } = await leerCuerpo(req);
            await mandar(numero, texto);
            return json(res, 200, { ok: true });
        }
        if (req.method === 'POST' && ruta === '/textos') {
            const nuevos = await leerCuerpo(req);
            for (const k of ['precios', 'horarios']) {
                if (typeof nuevos[k] === 'string' && nuevos[k].trim()) textos[k] = nuevos[k].slice(0, 2000);
                if (typeof nuevos[`${k}Activo`] === 'boolean') textos[`${k}Activo`] = nuevos[`${k}Activo`];
            }
            fs.writeFileSync(ARCHIVO_TEXTOS, JSON.stringify(textos, null, 2));
            return json(res, 200, { ok: true });
        }
        if (req.method === 'GET' && ruta === '/textos') return json(res, 200, textos);
        if (req.method === 'GET' && ruta === '/chats') {
            // Solo chats privados (nunca grupos). "guardado" = nombre en la agenda; vacío = no está agregado
            const lista = Object.values(chats).filter(c => esChatPrivado(c.jid) && !esMiMismo(c.jid) && (c.texto || c.numero || c.nombre)).sort((a, b) => b.ts - a.ts).slice(0, 60)
                .map(c => ({ ...c, guardado: contactos[c.jid] || (c.numero && contactos[c.numero + '@s.whatsapp.net']) || '' }));
            return json(res, 200, { chats: lista });
        }
        return json(res, 404, { error: 'No existe.' });
    } catch (e) { return json(res, 400, { error: e.message }); }
}).listen(PUERTO, () => console.log(`💈 Bot de la barbería escuchando en el puerto ${PUERTO}`));

conectar().catch(e => console.error('Error al conectar:', e.message));
