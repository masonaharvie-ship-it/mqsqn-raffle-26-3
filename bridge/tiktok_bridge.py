#!/usr/bin/env python3
"""
mqsqn Raffle - TikTok LIVE bridge.

Reads your TikTok @ from the mod's settings file, connects to your LIVE chat, and
forwards every chat message to the mod over a loopback socket (127.0.0.1 only).
Change the @ in the in-game menu and this script switches accounts within ~2 seconds.

Usage:
    pip install -r requirements.txt
    python tiktok_bridge.py                      # auto-finds the config
    python tiktok_bridge.py --config "C:\\path\\to\\.minecraft\\config\\mqsqn-raffle.properties"

You must be LIVE on TikTok for the connection to succeed. This uses the unofficial
TikTokLive library, which can break when TikTok changes things; update it with
    pip install -U TikTokLive
"""
import argparse
import asyncio
import json
import os
import sys
from pathlib import Path

try:
    from TikTokLive import TikTokLiveClient
    from TikTokLive.events import CommentEvent, ConnectEvent, DisconnectEvent
except ImportError:
    print("Missing dependency. Run:  pip install -r requirements.txt")
    sys.exit(1)

CONFIG_NAME = "mqsqn-raffle.properties"


def find_config(explicit):
    if explicit:
        return Path(explicit)
    home = Path.home()
    candidates = [
        Path.cwd() / CONFIG_NAME,
        Path.cwd() / "config" / CONFIG_NAME,
        Path(os.environ.get("APPDATA", "")) / ".minecraft" / "config" / CONFIG_NAME,
        home / ".minecraft" / "config" / CONFIG_NAME,
        home / "Library" / "Application Support" / "minecraft" / "config" / CONFIG_NAME,
    ]
    for c in candidates:
        if c.is_file():
            return c
    return None


def read_config(path):
    cfg = {}
    try:
        for line in path.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if not line or line[0] in "#!" or "=" not in line:
                continue
            k, v = line.split("=", 1)
            cfg[k.strip()] = v.strip().replace("\\:", ":").replace("\\=", "=")
    except OSError:
        pass
    return cfg


class Bridge:
    def __init__(self, config_path):
        self.config_path = config_path
        self.status = "STARTING"
        self.outbox = asyncio.Queue(maxsize=2000)
        self.current_user = None
        self.task = None
        self.client = None

    # ---- messages to the mod -------------------------------------------------
    def post(self, obj):
        try:
            self.outbox.put_nowait(obj)
        except asyncio.QueueFull:
            pass

    async def sender(self):
        writer = None
        while True:
            cfg = read_config(self.config_path)
            token = cfg.get("bridge.token", "")
            port = int(cfg.get("bridge.port", "8765") or 8765)
            if writer is None:
                try:
                    _, writer = await asyncio.open_connection("127.0.0.1", port)
                    print(f"[bridge] connected to Minecraft on port {port}")
                except OSError:
                    await asyncio.sleep(2)
                    continue
            msg = await self.outbox.get()
            msg["token"] = token
            try:
                writer.write((json.dumps(msg) + "\n").encode("utf-8"))
                await writer.drain()
            except (OSError, ConnectionError):
                print("[bridge] lost connection to Minecraft, retrying...")
                try:
                    writer.close()
                except Exception:
                    pass
                writer = None

    async def heartbeat(self):
        while True:
            self.post({"type": "heartbeat", "status": self.status})
            await asyncio.sleep(3)

    # ---- TikTok ----------------------------------------------------------------
    def make_client(self, user):
        client = TikTokLiveClient(unique_id=user)

        @client.on(ConnectEvent)
        async def on_connect(event):
            self.status = f"CONNECTED @{user}"
            print(f"[tiktok] connected to @{user}")

        @client.on(DisconnectEvent)
        async def on_disconnect(event):
            self.status = f"DISCONNECTED @{user}"

        @client.on(CommentEvent)
        async def on_comment(event):
            u = getattr(event.user, "unique_id", None) or getattr(event.user, "nickname", "") or ""
            self.post({"type": "comment", "username": u, "comment": event.comment or ""})

        return client

    async def run_client(self, user):
        while True:
            self.client = self.make_client(user)
            try:
                self.status = f"CONNECTING @{user}"
                await self.client.connect()
                self.status = f"DISCONNECTED @{user}"
            except asyncio.CancelledError:
                raise
            except Exception as e:
                if type(e).__name__ == "UserOfflineError":
                    self.status = f"@{user} IS NOT LIVE"
                else:
                    self.status = f"ERROR: {type(e).__name__}"
                    print(f"[tiktok] {type(e).__name__}: {e}")
            await asyncio.sleep(10)

    async def stop_client(self):
        if self.task:
            self.task.cancel()
            try:
                await self.task
            except BaseException:
                pass
            self.task = None
        if self.client:
            try:
                await self.client.disconnect()
            except Exception:
                pass
            self.client = None

    async def watch_config(self):
        while True:
            user = read_config(self.config_path).get("tiktok.username", "").lstrip("@").strip()
            if user != self.current_user:
                await self.stop_client()
                self.current_user = user
                if user:
                    print(f"[bridge] watching @{user}")
                    self.task = asyncio.create_task(self.run_client(user))
                else:
                    self.status = "NO TIKTOK @ SET - type it in the menu"
            await asyncio.sleep(2)

    async def run(self):
        await asyncio.gather(self.sender(), self.heartbeat(), self.watch_config())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--config", help=f"path to {CONFIG_NAME} (in .minecraft/config)")
    args = ap.parse_args()
    path = find_config(args.config)
    if not path:
        print(f"Could not find {CONFIG_NAME}. Launch Minecraft once with the mod, then run:")
        print('  python tiktok_bridge.py --config "<path to .minecraft>/config/mqsqn-raffle.properties"')
        sys.exit(1)
    print(f"[bridge] using {path}")
    try:
        asyncio.run(Bridge(path).run())
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
