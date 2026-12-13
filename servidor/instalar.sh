#!/bin/bash
# 💈 Instala el bot de la barbería en el servidor (Ubuntu) como servicio aparte de Asuna.
# Uso (como root):  bash instalar.sh
set -e
DIR=/root/barberia-bot
REPO=https://github.com/johandavidperez33-cmd/barberia-citas
# Se trae la última versión tal cual (reset en vez de pull: un archivo cambiado en el servidor bloqueaba el pull).
# La sesión, la clave, los textos y los chats no se tocan: están fuera de git (.gitignore).
if [ -d "$DIR/.git" ]; then
    git -C "$DIR" fetch -q origin
    git -C "$DIR" reset -q --hard "origin/$(git -C "$DIR" rev-parse --abbrev-ref HEAD)"
else git clone -q "$REPO" "$DIR"; fi
cd "$DIR/servidor"
npm install --omit=dev --no-audit --no-fund
# La clave se crea una sola vez y se guarda en clave.txt (se pone en ⚙️ de la app)
[ -f clave.txt ] || head -c 18 /dev/urandom | base64 | tr -dc A-Za-z0-9 > clave.txt
chmod 600 clave.txt
cat > /etc/systemd/system/barberia-bot.service <<SERVICIO
[Unit]
Description=Bot de WhatsApp de la barberia
After=network-online.target

[Service]
WorkingDirectory=$DIR/servidor
ExecStart=/bin/bash -c 'CLAVE=\$(cat clave.txt) exec node --max-old-space-size=40 --max-semi-space-size=1 --optimize-for-size bot.js'
Restart=always
RestartSec=5
# Poca RAM: usa ~90-100 MB (Node + la conexión de WhatsApp); si pasa de 160 MB se reinicia solo
MemoryHigh=130M
MemoryMax=160M
Environment=PUERTO=8100

[Install]
WantedBy=multi-user.target
SERVICIO
systemctl daemon-reload
systemctl enable --now barberia-bot
systemctl restart barberia-bot
command -v ufw >/dev/null && ufw allow 8100/tcp >/dev/null 2>&1 || true
echo
echo "✅ Bot de la barbería instalado y corriendo."
echo "   Dirección para la app:  http://$(curl -s -4 ifconfig.me || hostname -I | cut -d' ' -f1):8100"
echo "   Clave para la app:      $(cat clave.txt)"
