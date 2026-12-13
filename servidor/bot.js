// ==========================================
// 💈 Bot de WhatsApp de la barbería (aparte de Asuna)
// Solo MANDA los mensajes que le pide la app Barbería Citas. No lee ni responde nada.
//
// Rutas (todas con el encabezado  Authorization: Bearer <CLAVE>):
//   POST /codigo   {"numero":"573001234567"} → código para vincular el WhatsApp de la barbería
//   GET  /estado                               → {"conectado":true,"numero":"57..."}
//   POST /mensaje  {"numero":"57...","texto":"..."} → manda el mensaje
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
    });
    sock = s;
    s.ev.on('creds.update', saveCreds);
    s.ev.on('connection.update', ({ connection, lastDisconnect }) => {
        if (s !== sock) return; // conexión vieja
        if (connection === 'open') {
            conectado = true;
            console.log(`✅ WhatsApp de la barbería conectado: ${soloDigitos(s.user?.id?.split(':')[0])}`);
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
    // No se escucha ningún mensaje entrante: este bot nunca responde.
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
    const n = soloDigitos(numero);
    if (n.length < 7) throw new Error('Número no válido.');
    if (!conectado || !sock) throw new Error('El WhatsApp de la barbería no está conectado.');
    await sock.sendMessage(`${n}@s.whatsapp.net`, { text: String(texto || '').slice(0, 4000) });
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
            return json(res, 200, { conectado, numero: conectado ? soloDigitos(sock?.user?.id?.split(':')[0]) : '' });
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
        return json(res, 404, { error: 'No existe.' });
    } catch (e) { return json(res, 400, { error: e.message }); }
}).listen(PUERTO, () => console.log(`💈 Bot de la barbería escuchando en el puerto ${PUERTO}`));

conectar().catch(e => console.error('Error al conectar:', e.message));
