#include <time.h>
#include <WiFi.h>
#include <WiFiUdp.h>
#include "DFRobotDFPlayerMini.h"

const char* WIFI_SSID = "Vanya";
const char* WIFI_PASSWORD = "085283934966";
const char* PHONE_IP = "10.27.164.230";
const int UDP_PORT = 12345;
WiFiUDP udp;

const int buttonPin = 13;
const int NUM_LEDS = 8;
const int ledPins[NUM_LEDS] = {33, 14, 27, 19, 25, 26, 32, 4};
const int ledColors[NUM_LEDS] = {0, 0, 0, 0, 1, 1, 1, 1};

DFRobotDFPlayerMini myDFPlayer;
bool dfPlayerReady = false;

unsigned long lastDebounceTime = 0;
unsigned long debounceDelay = 50;
int lastButtonState = HIGH;
int currentButtonState = HIGH;
unsigned long lastStateChangeTime = 0;
const unsigned long cooldownDuration = 500;  // Back to 500ms for normal operation

unsigned long lastUDPResend = 0;
const unsigned long UDP_RESEND_INTERVAL = 30000;
unsigned long lastWiFiCheck = 0;

bool wifiSebelumnyaTerhubung = true;
int jumlahReconnectGagal = 0;

const int STATE_CLEAN_NO_LIGHT = 0;
const int STATE_OCCUPIED_GREEN = 1;
const int STATE_DIRTY_RED = 2;
const int NUM_STATES = 3;
int currentTableState = STATE_CLEAN_NO_LIGHT;
String currentStatusString = "CLEAN";

int ledAnimIndex = 0;
unsigned long lastLedAnimTime = 0;
const unsigned long ledAnimInterval = 200;

char tableNumber = '2';

void updateLeds() {
  for (int i = 0; i < NUM_LEDS; i++) {
    digitalWrite(ledPins[i], LOW);
  }

  Serial.print("Memperbarui LED untuk status: ");
  if (currentTableState == STATE_CLEAN_NO_LIGHT) {
    Serial.println("CLEAN (Tidak Ada Lampu)");
  } else if (currentTableState == STATE_OCCUPIED_GREEN) {
    Serial.println("OCCUPIED (LED Hijau)");
    for (int i = 0; i < NUM_LEDS; i++) {
      if (ledColors[i] == 1) {
        digitalWrite(ledPins[i], HIGH);
      }
    }
  } else if (currentTableState == STATE_DIRTY_RED) {
    Serial.println("DIRTY (LED Merah)");
    for (int i = 0; i < NUM_LEDS; i++) {
      if (ledColors[i] == 0) {
        digitalWrite(ledPins[i], HIGH);
      }
    }
  }
}

void sendStatusUDP(unsigned long timestamp) {
    if (WiFi.status() != WL_CONNECTED) {
        if (wifiSebelumnyaTerhubung) {
            Serial.println(">>> PERINGATAN: WiFi TERPUTUS - UDP dinonaktifkan");
            wifiSebelumnyaTerhubung = false;
        }
        return;
    }

    byte packet[6];
    packet[0] = tableNumber;
    packet[1] = currentStatusString[0];
    packet[2] = (timestamp >> 24) & 0xFF;
    packet[3] = (timestamp >> 16) & 0xFF;
    packet[4] = (timestamp >> 8) & 0xFF;
    packet[5] = timestamp & 0xFF;

    udp.beginPacket(PHONE_IP, UDP_PORT);
    udp.write(packet, 6);
    udp.endPacket();

    if (timestamp != 0) {
        Serial.println("UDP: Mengirim perubahan status ke aplikasi");
    }
}

void sendStatusUDP() {
    sendStatusUDP(0);
}

void setup() {
  Serial.begin(115200);
  delay(1000);

  Serial.println("\n======================================");
  Serial.println("SMART TABLE INDICATOR - MEJA " + String(tableNumber));
  Serial.println("======================================");

  pinMode(buttonPin, INPUT_PULLUP);
  for (int i = 0; i < NUM_LEDS; i++) {
    pinMode(ledPins[i], OUTPUT);
    digitalWrite(ledPins[i], LOW);
  }

  updateLeds();
  Serial.println("✓ Perangkat keras diinisialisasi");
  Serial.println("  Status awal: " + currentStatusString);

  Serial.print("• Menginisialisasi DFPlayer...");
  Serial2.begin(9600, SERIAL_8N1, 16, 17);
  if (!myDFPlayer.begin(Serial2)) {
    Serial.println(" GAGAL!");
    Serial.println("  Periksa koneksi/kartu SD");
    dfPlayerReady = false;
  } else {
    Serial.println(" BERHASIL");
    myDFPlayer.volume(20);
    dfPlayerReady = true;
  }

  Serial.print("• Menyambung ke WiFi '" + String(WIFI_SSID) + "'");
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  int wifiConnectTry = 0;
  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
    if (wifiConnectTry++ > 20) {
      Serial.println("\n✗ GAGAL terhubung ke WiFi");
      Serial.println("  Sistem tetap berjalan tanpa koneksi");
      wifiSebelumnyaTerhubung = false;
      return;
    }
  }

  Serial.println("\n✓ WiFi TERHUBUNG!");
  Serial.print("  IP Perangkat: ");
  Serial.println(WiFi.localIP());
  Serial.print("  Gateway: ");
  Serial.println(WiFi.gatewayIP());
  Serial.print("  Kekuatan Sinyal: ");
  Serial.print(WiFi.RSSI());
  Serial.println(" dBm");

  Serial.print("• Sinkronisasi waktu NTP...");
  configTime(7 * 3600, 0, "pool.ntp.org", "time.nist.gov");
  time_t now = 0;
  struct tm timeinfo = { 0 };
  int retry = 0;
  while (timeinfo.tm_year < (2025 - 1900) && ++retry < 10) {
      delay(1000);
      time(&now);
      localtime_r(&now, &timeinfo);
  }
  Serial.println(" BERHASIL");

  if (dfPlayerReady) {
      Serial.println("♪ Memutar notifikasi WiFi terhubung");
      myDFPlayer.playMp3Folder(3);
      delay(3500);
  }

  udp.begin(UDP_PORT);
  Serial.println("✓ UDP listener aktif pada port " + String(UDP_PORT));

  sendStatusUDP();

  Serial.println("\n======================================");
  Serial.println("SISTEM SIAP - Monitoring dimulai");
  Serial.println("======================================\n");
}

void loop() {
  int reading = digitalRead(buttonPin);

  if (reading != lastButtonState) {
    lastDebounceTime = millis();
  }

  if ((millis() - lastDebounceTime) > debounceDelay) {
    if (reading != currentButtonState) {
      currentButtonState = reading;

      if (currentButtonState == LOW) {
        if ((millis() - lastStateChangeTime) > cooldownDuration) {
          unsigned long buttonTime = millis();
          lastStateChangeTime = buttonTime;

          currentTableState = (currentTableState + 1) % NUM_STATES;

          Serial.println("\n>>> TOMBOL DITEKAN <<<");

          if (currentTableState == STATE_CLEAN_NO_LIGHT) {
            currentStatusString = "CLEAN";
            Serial.println("Status: CLEAN (Meja Bersih)");
            updateLeds();
          } else if (currentTableState == STATE_OCCUPIED_GREEN) {
            currentStatusString = "OCCUPIED";
            Serial.println("Status: OCCUPIED (Meja Terisi)");
            updateLeds();
            if (dfPlayerReady) {
              Serial.println("♪ Audio: Pelanggan datang");
              myDFPlayer.playMp3Folder(1);
            }
          } else if (currentTableState == STATE_DIRTY_RED) {
            currentStatusString = "DIRTY";
            Serial.println("Status: DIRTY (Perlu Dibersihkan)");
            updateLeds();
            if (dfPlayerReady) {
              Serial.println("♪ Audio: Perlu pembersihan");
              myDFPlayer.playMp3Folder(2);
            }
          }

          unsigned long hardwareLatency = millis() - buttonTime;
          Serial.printf("Latensi hardware: %lu ms\n", hardwareLatency);

          sendStatusUDP(millis() / 1000);

          ledAnimIndex = 0;
          lastLedAnimTime = millis();

        } else {
          Serial.println("\n! Tombol ditekan dalam periode cooldown");
          Serial.print("  Sisa cooldown: ");
          Serial.print((cooldownDuration - (millis() - lastStateChangeTime)) / 1000);
          Serial.println(" detik");
        }
      }
    }
  }
  lastButtonState = reading;

  // LED animation
  if (currentTableState == STATE_OCCUPIED_GREEN || currentTableState == STATE_DIRTY_RED) {
    int colorToChase = (currentTableState == STATE_OCCUPIED_GREEN) ? 1 : 0;
    if (millis() - lastLedAnimTime > ledAnimInterval) {
      lastLedAnimTime = millis();

      for (int i = 0; i < NUM_LEDS; i++) {
        digitalWrite(ledPins[i], LOW);
      }

      int count = 0;
      int ledToLight = -1;
      for (int i = 0; i < NUM_LEDS; i++) {
        if (ledColors[i] == colorToChase) {
          if (count == ledAnimIndex) {
            ledToLight = i;
            break;
          }
          count++;
        }
      }

      if (ledToLight != -1) {
        digitalWrite(ledPins[ledToLight], HIGH);
      }

      int numColorLeds = 0;
      for (int c : ledColors) {
        if (c == colorToChase) numColorLeds++;
      }
      ledAnimIndex = (ledAnimIndex + 1) % numColorLeds;
    }
  } else {
     for (int i = 0; i < NUM_LEDS; i++) {
        digitalWrite(ledPins[i], LOW);
      }
  }

  if (millis() - lastUDPResend > UDP_RESEND_INTERVAL) {
    lastUDPResend = millis();
    sendStatusUDP();
  }

  if (millis() - lastWiFiCheck > 10000) {
    lastWiFiCheck = millis();

    if (WiFi.status() != WL_CONNECTED) {
      if (wifiSebelumnyaTerhubung) {
        Serial.println("\n>>> PERINGATAN: KONEKSI WiFi TERPUTUS!");
        Serial.print("    Waktu: ");
        Serial.println(millis() / 1000);
        wifiSebelumnyaTerhubung = false;
        jumlahReconnectGagal = 0;
      }

      Serial.print(">>> Mencoba menyambung kembali... (Percobaan ");
      Serial.print(++jumlahReconnectGagal);
      Serial.println(")");

      WiFi.disconnect();
      delay(100);
      WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

      int waitCount = 0;
      while (WiFi.status() != WL_CONNECTED && waitCount < 10) {
          delay(500);
          Serial.print(".");
          waitCount++;
      }

      if (WiFi.status() == WL_CONNECTED) {
          Serial.println("\n>>> WIFI TERSAMBUNG KEMBALI!");
          wifiSebelumnyaTerhubung = true;
      } else {
          Serial.println("\n>>> Gagal reconnect, coba lagi 10 detik kemudian");
      }
    }
  }

  delay(10);
}

