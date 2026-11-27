package com.endang.scannerobdii.media

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import java.net.URLEncoder

class MultimediaController(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    var currentTrackUri: String? = null
        private set
    var currentTrackTitle: String = "Belum ada lagu dipilih"
        private set
    var isPlaying: Boolean = false
        private set

    fun playAudioUri(uriString: String, title: String): Boolean {
        return try {
            stopAudio()
            val mp = MediaPlayer().apply {
                setDataSource(context, Uri.parse(uriString))
                prepare()
                start()
                setOnCompletionListener {
                    this@MultimediaController.isPlaying = false
                }
            }
            mediaPlayer = mp
            currentTrackUri = uriString
            currentTrackTitle = title
            isPlaying = true
            true
        } catch (_: Exception) {
            isPlaying = false
            false
        }
    }

    fun togglePlayPause(): Boolean {
        val mp = mediaPlayer ?: return false
        return try {
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            } else {
                mp.start()
                isPlaying = true
            }
            isPlaying
        } catch (_: Exception) {
            false
        }
    }

    fun stopAudio() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        isPlaying = false
    }

    fun buildYouTubeUrl(queryOrInput: String): String {
        val trimmed = queryOrInput.trim()
        if (trimmed.isEmpty()) return "https://m.youtube.com"
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return "https://m.youtube.com/results?search_query=$encoded"
    }

    fun buildGoogleMapsUrl(destinationOrQuery: String): String {
        val trimmed = destinationOrQuery.trim()
        if (trimmed.isEmpty()) {
            return "https://www.openstreetmap.org/?mlat=-6.1783&mlon=106.6319#map=12/-6.1783/106.6319"
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return "https://www.openstreetmap.org/search?query=$encoded"
    }

    fun buildEmbeddedMapHtml(destinationOrQuery: String, reloadNonce: Int): String {
        val safeQuery = destinationOrQuery.trim().ifEmpty { "Tangerang" }
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("'", "\\'")
            .replace("<", "&lt;")

        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
              <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
              <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
              <style>
                html, body, #map {
                  width: 100%;
                  height: 100%;
                  margin: 0;
                  padding: 0;
                  background: #0d1b2a;
                  color: #ffffff;
                  font-family: sans-serif;
                }
                .hud {
                  position: fixed;
                  top: 8px;
                  left: 8px;
                  right: 8px;
                  z-index: 999;
                  background: rgba(13, 27, 42, 0.9);
                  border: 1px solid #00e5ff;
                  border-radius: 8px;
                  padding: 6px 10px;
                  font-size: 12px;
                }
              </style>
            </head>
            <body data-nonce="$reloadNonce">
              <div id="hud" class="hud">Peta: $safeQuery</div>
              <div id="map"></div>
              <script>
                var map = L.map('map').setView([-6.1783, 106.6319], 13);
                L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
                  maxZoom: 19,
                  attribution: '&copy; OpenStreetMap'
                }).addTo(map);

                var marker = L.marker([-6.1783, 106.6319]).addTo(map);
                marker.bindPopup("$safeQuery").openPopup();

                var q = "$safeQuery";
                if (q.length > 0) {
                  fetch("https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" + encodeURIComponent(q))
                    .then(function(r) { return r.json(); })
                    .then(function(data) {
                      if (data && data.length > 0) {
                        var lat = parseFloat(data[0].lat);
                        var lon = parseFloat(data[0].lon);
                        map.setView([lat, lon], 15);
                        marker.setLatLng([lat, lon]);
                        marker.bindPopup(data[0].display_name).openPopup();
                        document.getElementById("hud").innerText = "Lokasi: " + data[0].display_name;
                      } else {
                        document.getElementById("hud").innerText = "Lokasi tidak ditemukan: " + q;
                      }
                    })
                    .catch(function() {
                      document.getElementById("hud").innerText = "Mode peta: " + q + " (periksa koneksi internet)";
                    });
                }

                if (navigator.geolocation) {
                  navigator.geolocation.getCurrentPosition(function(pos) {
                    var uLat = pos.coords.latitude;
                    var uLon = pos.coords.longitude;
                    L.circleMarker([uLat, uLon], {
                      radius: 7,
                      color: "#76ff03",
                      fillColor: "#76ff03",
                      fillOpacity: 0.9
                    }).addTo(map).bindPopup("Posisi Anda");
                  }, function() {});
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    fun handleSpecialScheme(rawUrl: String): Boolean {
        val lower = rawUrl.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return false
        }
        return try {
            if (lower.startsWith("intent://")) {
                val parsed = Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME)
                val fallbackUrl = parsed.getStringExtra("browser_fallback_url")
                if (!fallbackUrl.isNullOrBlank()) {
                    val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(webIntent)
                    return true
                }
                parsed.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(parsed)
                true
            } else {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }
        } catch (_: Exception) {
            true
        }
    }

    fun launchExternalMapsNavigation(destinationOrQuery: String): String {
        val trimmed = destinationOrQuery.trim()
        val navUri = if (trimmed.isEmpty()) {
            Uri.parse("https://maps.google.com/?q=Indonesia")
        } else {
            Uri.parse("google.navigation:q=${Uri.encode(trimmed)}")
        }
        val primaryIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(primaryIntent)
            "Membuka aplikasi navigasi untuk: ${if (trimmed.isEmpty()) "Peta" else trimmed}"
        } catch (_: Exception) {
            try {
                val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(buildGoogleMapsUrl(trimmed))).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
                "Membuka peta di browser untuk: ${if (trimmed.isEmpty()) "Peta" else trimmed}"
            } catch (_: Exception) {
                "Gagal membuka aplikasi peta eksternal. Gunakan peta bawaan di bawah."
            }
        }
    }
}
