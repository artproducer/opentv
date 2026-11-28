/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.pairing

/** A self-contained, offline-capable form served by the TV while pairing is active. */
object PairingPage {

    fun form(token: String, error: String?, language: String = "en"): String {
        val lang = language.takeIf { it == "es" } ?: "en"
        val translatedError = if (lang == "es") when {
            error == "Please fill in the server address." -> "Ingresa la dirección del servidor."
            error?.startsWith("That code doesn't match") == true -> {
                val attempts = Regex("(\\d+) attempts left").find(error)?.groupValues?.getOrNull(1).orEmpty()
                "El código no coincide con el del televisor. Quedan $attempts intentos."
            }
            else -> error
        } else error

        return page(
            """
            <header>
              <div class="language"><label for="language" data-i18n="language">Language</label>
                <select id="language" aria-label="Language"><option value="en">English</option><option value="es">Español</option></select>
              </div>
              <h1 data-i18n="title">Set up OpenTV</h1>
              <p class="sub" data-i18n="intro">Filling this in here beats using the remote.</p>
            </header>

            ${if (translatedError != null) "<div class=\"error\" id=\"formError\" data-en=\"${escape(error.orEmpty())}\" data-es=\"${escape(translatedError)}\">${escape(translatedError)}</div>" else ""}

            <form method="post" action="/submit" autocomplete="off">
              <input type="hidden" name="t" value="${escape(token)}">
              <input type="hidden" name="lang" id="lang" value="$lang">

              <div class="seg">
                <label class="segbtn"><input type="radio" name="kind" value="xtream" checked onchange="toggle()"><span data-i18n="xtream">Xtream login</span></label>
                <label class="segbtn"><input type="radio" name="kind" value="m3u" onchange="toggle()"><span data-i18n="m3u">M3U playlist</span></label>
              </div>

              <label for="name"><span data-i18n="name">Name</span> <span class="opt" data-i18n="optional">optional</span></label>
              <input id="name" name="name" type="text" data-i18n-placeholder="namePlaceholder" placeholder="Living room provider">

              <label for="url" id="url-label">Server address</label>
              <input id="url" name="url" type="url" inputmode="url" required placeholder="http://example.com:8080" autocapitalize="off" autocorrect="off" spellcheck="false">
              <p class="hint" id="url-hint">Paste the whole line from your provider if that's easier — extra bits get trimmed.</p>

              <div id="creds">
                <label for="username" data-i18n="username">Username</label>
                <input id="username" name="username" type="text" autocapitalize="off" autocorrect="off" spellcheck="false">
                <label for="password" data-i18n="password">Password</label>
                <input id="password" name="password" type="password">
              </div>

              <label for="epg"><span data-i18n="guide">Guide (XMLTV) URL</span> <span class="opt" data-i18n="optional">optional</span></label>
              <input id="epg" name="epg" type="url" inputmode="url" autocapitalize="off" autocorrect="off" spellcheck="false">
              <p class="hint" data-i18n="guideHint">Leave blank to use your provider's guide automatically.</p>

              <hr>
              <label for="code" data-i18n="codeLabel">Code shown on the TV</label>
              <input id="code" name="code" type="text" inputmode="numeric" pattern="[0-9]*" maxlength="6" required class="code" placeholder="000000" autocomplete="one-time-code">
              <p class="hint" data-i18n="codeHint">This is what proves it's you standing in front of the telly.</p>
              <button type="submit" data-i18n="submit">Send to TV</button>
            </form>

            <p class="privacy" data-i18n="privacy">This page is served by your television, over your own network. What you type goes straight to it and nowhere else — there is no OpenTV account and no OpenTV server.</p>

            <script>
              var words = {
                en: {language:'Language',title:'Set up OpenTV',intro:'Filling this in here beats using the remote.',xtream:'Xtream login',m3u:'M3U playlist',name:'Name',optional:'optional',namePlaceholder:'Living room provider',server:'Server address',playlist:'Playlist URL',portal:'Portal URL',serverHint:"Paste the whole line from your provider if that's easier — extra bits get trimmed.",playlistHint:'The full http link to your .m3u or .m3u8 file.',username:'Username',password:'Password',guide:'Guide (XMLTV) URL',guideHint:"Leave blank to use your provider's guide automatically.",codeLabel:'Code shown on the TV',codeHint:"This is what proves it's you standing in front of the telly.",submit:'Send to TV',privacy:'This page is served by your television, over your own network. What you type goes straight to it and nowhere else — there is no OpenTV account and no OpenTV server.'},
                es: {language:'Idioma',title:'Configura OpenTV',intro:'Completar estos datos aquí es más fácil que usar el control remoto.',xtream:'Acceso Xtream',m3u:'Lista M3U',name:'Nombre',optional:'opcional',namePlaceholder:'Proveedor de la sala',server:'Dirección del servidor',playlist:'URL de la lista',portal:'URL del portal',serverHint:'Pega el enlace completo de tu proveedor si te resulta más fácil; se quitarán las partes adicionales.',playlistHint:'El enlace http completo a tu archivo .m3u o .m3u8.',username:'Usuario',password:'Contraseña',guide:'URL de la guía (XMLTV)',guideHint:'Déjalo vacío para usar automáticamente la guía de tu proveedor.',codeLabel:'Código que aparece en el televisor',codeHint:'Este código confirma que estás frente al televisor.',submit:'Enviar al televisor',privacy:'Esta página la sirve tu televisor dentro de tu red. Los datos se envían directamente al televisor; no hay una cuenta ni un servidor de OpenTV.'}
              };
              var currentLanguage = '$lang';
              function applyLanguage(lang) {
                currentLanguage = words[lang] ? lang : 'en';
                var w = words[currentLanguage];
                document.documentElement.lang = currentLanguage;
                document.getElementById('lang').value = currentLanguage;
                document.querySelectorAll('[data-i18n]').forEach(function(node){ node.textContent = w[node.getAttribute('data-i18n')]; });
                document.querySelectorAll('[data-i18n-placeholder]').forEach(function(node){ node.placeholder = w[node.getAttribute('data-i18n-placeholder')]; });
                var errorBox = document.getElementById('formError');
                if (errorBox) errorBox.textContent = errorBox.getAttribute('data-' + currentLanguage);
                toggle();
                try { localStorage.setItem('opentv-language', currentLanguage); } catch (_) {}
              }
              function toggle() {
                var isM3u = document.querySelector('input[name=kind]:checked').value === 'm3u';
                var w = words[currentLanguage];
                document.getElementById('creds').style.display = isM3u ? 'none' : 'block';
                document.getElementById('url-label').textContent = isM3u ? w.playlist : (document.querySelector('input[name=kind]:checked').value === 'xtream' ? w.server : w.portal);
                document.getElementById('url-hint').textContent = isM3u ? w.playlistHint : w.serverHint;
                document.getElementById('username').required = !isM3u;
                document.getElementById('password').required = !isM3u;
              }
              document.getElementById('language').addEventListener('change', function(){ applyLanguage(this.value); });
              var savedLanguage = '$lang';
              try { savedLanguage = localStorage.getItem('opentv-language') || navigator.language.slice(0,2) || savedLanguage; } catch (_) {}
              if (!words[savedLanguage]) savedLanguage = '$lang';
              document.getElementById('language').value = savedLanguage;
              applyLanguage(savedLanguage);
            </script>
            """.trimIndent(),
            lang,
        )
    }

    fun message(title: String, body: String, language: String = "en"): String {
        val es = language == "es"
        val translatedTitle = if (es && title == "Too many attempts") "Demasiados intentos" else if (es && title == "Sent to your TV") "Enviado al televisor" else title
        val translatedBody = if (es && title == "Too many attempts") "Inicia el emparejamiento de nuevo en el televisor para obtener otro código."
            else if (es && title == "Sent to your TV") "Ya puedes dejar el teléfono; el resto se completa en el televisor."
            else body
        return page("<h1>${escape(translatedTitle)}</h1><p class=\"sub\">${escape(translatedBody)}</p>", language)
    }

    private fun page(content: String, language: String): String = """
        <!DOCTYPE html>
        <html lang="$language">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
        <meta name="robots" content="noindex, nofollow">
        <title>OpenTV</title>
        <style>
          :root { --bg:#07080c; --surface:#12141d; --line:#2a2f3d; --text:#e8eaf0; --muted:#a8aec0; --accent:#7c93ff; --err:#ff6b6b; }
          * { box-sizing:border-box; -webkit-tap-highlight-color:transparent; }
          body { margin:0; background:var(--bg); color:var(--text); padding:28px 20px 64px; font:16px/1.6 -apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; }
          .wrap { max-width:460px; margin:0 auto; } header { position:relative; }
          h1 { font-size:1.7rem; margin:0 0 6px; letter-spacing:-.02em; }
          .sub { color:var(--muted); margin:0 0 24px; }
          .language { display:flex; align-items:center; justify-content:flex-end; gap:8px; margin-bottom:16px; color:var(--muted); font-size:.85rem; }
          select { padding:8px 10px; border:1px solid var(--line); border-radius:9px; background:var(--surface); color:var(--text); font-size:15px; }
          label { display:block; font-size:.9rem; font-weight:600; margin:18px 0 6px; }
          .opt { font-weight:400; color:var(--muted); font-size:.82rem; }
          input[type=text], input[type=url], input[type=password] { width:100%; padding:14px; font-size:17px; background:var(--surface); color:var(--text); border:1px solid var(--line); border-radius:10px; }
          input:focus, select:focus { outline:3px solid var(--accent); outline-offset:2px; }
          .code { font-size:26px; letter-spacing:.34em; text-align:center; font-weight:600; }
          .hint { color:var(--muted); font-size:.85rem; margin:6px 0 0; }
          .seg { display:flex; gap:8px; margin-bottom:6px; }
          .segbtn { flex:1; margin:0; }.segbtn input { position:absolute; opacity:0; pointer-events:none; }
          .segbtn span { display:block; text-align:center; padding:12px; background:var(--surface); border:1px solid var(--line); border-radius:10px; font-weight:500; font-size:.95rem; }
          .segbtn input:checked + span { background:#3a447a; border-color:var(--accent); }
          button { width:100%; margin-top:26px; padding:17px; font-size:17px; font-weight:600; background:var(--accent); color:#0a0c14; border:0; border-radius:999px; }
          button:focus-visible { outline:4px solid white; outline-offset:3px; } button:active { opacity:.85; }
          hr { border:0; border-top:1px solid var(--line); margin:28px 0 4px; }
          .error { background:#2a1416; border:1px solid var(--err); color:#ffc9c9; padding:12px 14px; border-radius:10px; margin-bottom:18px; font-size:.92rem; }
          .privacy { color:var(--muted); font-size:.82rem; margin-top:30px; }
        </style>
        </head>
        <body><div class="wrap">$content</div></body>
        </html>
    """.trimIndent()

    private fun escape(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")
}
