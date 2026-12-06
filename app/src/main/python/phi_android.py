"""Menjalankan server Phi Management (Flask) di dalam aplikasi Android."""
import os
import sys
import threading
import time

_server = None


def start(code_dir, port):
    """Mulai server di 127.0.0.1 dan kembalikan port yang dipakai."""
    global _server
    if _server is not None:
        return _server.server_port
    os.chdir(code_dir)
    if code_dir not in sys.path:
        sys.path.insert(0, code_dir)
    try:
        time.tzset()
    except Exception:
        pass
    from app import app, ensure_pin_file  # app.py proyek asli
    from werkzeug.serving import make_server

    ensure_pin_file()
    try:
        srv = make_server('127.0.0.1', port, app, threaded=True)
    except OSError:
        srv = make_server('127.0.0.1', 0, app, threaded=True)
    _server = srv
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv.server_port
