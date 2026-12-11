import json
import os
import socket
import struct
import time
import uuid

path = os.path.join(os.environ["TMPDIR"], "discord-ipc-0")
sock = socket.socket(socket.AF_UNIX)
sock.settimeout(5)
sock.connect(path)


def send(op, obj):
    payload = json.dumps(obj, separators=(",", ":")).encode()
    sock.sendall(struct.pack("<II", op, len(payload)) + payload)


def recv():
    header = sock.recv(8)
    if not header:
        return None
    op, length = struct.unpack("<II", header)
    data = b""
    while len(data) < length:
        chunk = sock.recv(length - len(data))
        if not chunk:
            break
        data += chunk
    return op, json.loads(data.decode())

# client_id is Eclipse's id from Discord's knowns apps list, if for whatever reason it ever changes, this will need an update
send(0, {"v": 1, "client_id": "413038514616139786"})
print("handshake:", recv())

nonce = str(uuid.uuid4())
send(1, {
    "cmd": "SET_ACTIVITY",
    "args": {
        "pid": os.getpid(),
        "activity": {
            "details": "Editing Main.java",
            "state": "Working on TestProject",
            "timestamps": {"start": int(time.time())},
            "assets": {
                "large_image": "java",
                "large_text": "Java",
                "small_image": "eclipse-ide-logo",
                "small_text": "Eclipse IDE",
            },
        },
    },
    "nonce": nonce,
})
print("set activity:", recv())

time.sleep(6)

send(1, {
    "cmd": "SET_ACTIVITY",
    "args": {"pid": os.getpid(), "activity": None},
    "nonce": str(uuid.uuid4()),
})
print("clear activity:", recv())

sock.close()
