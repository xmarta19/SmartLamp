// Copiar este ficheiro para secrets.h e preencher com os dados reais.
// O secrets.h nao vai para o GitHub (esta no .gitignore).
#pragma once

#define WIFI_SSID     "NOME_DA_REDE"        // rede de 2.4 GHz
#define WIFI_PASSWORD "PASSWORD_DA_REDE"

#define IOT_HUB_HOST  "smartlamp-hub.device.azure-devices.net"
#define DEVICE_ID     "smartlamp"

// Gerar no Cloud Shell:
// az iot hub generate-sas-token -n smartlamp-hub -d smartlamp --du 2592000
#define SAS_TOKEN     "SharedAccessSignature sr=...&sig=...&se=..."
