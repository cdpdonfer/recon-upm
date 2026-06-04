#!/bin/bash
echo "============================================"
echo " Visor de Precedentes - Recon Fer"
echo "============================================"
echo ""

IP=$(hostname -I 2>/dev/null | awk '{print $1}')
if [ -z "$IP" ]; then
    IP=$(ipconfig getifaddr en0 2>/dev/null || echo "desconocida")
fi

echo " Acceso local:  http://localhost:8080/visor_precedentes.html"
echo " Acceso movil:  http://$IP:8080/visor_precedentes.html"
echo ""
echo " Pulsa Ctrl+C para detener el servidor."
echo ""

python3 -m http.server 8080 &
SERVER_PID=$!
sleep 1

if command -v open &>/dev/null; then
    open http://localhost:8080/visor_precedentes.html
elif command -v xdg-open &>/dev/null; then
    xdg-open http://localhost:8080/visor_precedentes.html
fi

wait $SERVER_PID
