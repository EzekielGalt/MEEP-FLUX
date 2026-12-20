#!/usr/bin/env python3
"""
CLUSTER FLUX // LINUX /proc NEON PYGAME TERRARIUM
-------------------------------------------------
Real-time Linux system monitor that reads live CPU, per-core load, RAM, swap,
network I/O, uptime, and running process statistics directly from /proc and
renders them as a chaotic neon bio-electric terrarium in Pygame.

Zero required dependencies beyond Python 3 stdlib + pygame (optional numpy
unlocks procedural glitch synth audio).

Usage:
    python3 cluster_flux_terrarium.py
    python3 cluster_flux_terrarium.py --palette toxic_acid --max-entities 42
    python3 cluster_flux_terrarium.py --udp 127.0.0.1:9999
    python3 cluster_flux_terrarium.py --dump   # Headless JSON /proc snapshot

Controls inside the terrarium:
    Drag critter   Fling a process entity around the glass tank
    Hover/Click    Inspect PID, name, state, CPU%, RSS MB, and threads
    SPACE          Hyper-Meep Overdrive (lightning & chaos surge)
    Y              Toggle Neon Yo-Yo hunting the #1 CPU hog (visual only!)
    N              Trigger Neon Packet / Taco Rain
    T              Toggle Acid Trails smear mode
    F              Freeze / thaw critters (great for inspecting PIDs)
    L              Toggle compact PID labels on critters
    P              Cycle the 4 live Cluster Flux neon palettes
    M              Toggle optional procedural glitch synth SFX
    ESC / Q        Quit cleanly
"""

from __future__ import annotations

import argparse
from collections import deque
from dataclasses import dataclass, field
import json
import math
import os
import random
import socket
import sys
import time
from typing import Dict, List, Optional, Tuple


# ---------------------------------------------------------------------------
# Palettes (synced with the Cluster Flux Android app)
# ---------------------------------------------------------------------------

PALETTES: Dict[str, dict] = {
    "cyber_neon": {
        "name": "CYBER NEON",
        "bg": (6, 8, 16),
        "tank_bg": (9, 13, 28),
        "primary": (0, 245, 255),
        "secondary": (255, 40, 195),
        "tertiary": (255, 215, 0),
        "green": (110, 255, 120),
        "pool_fill": (14, 38, 68),
        "pool_border": (0, 220, 255),
        "pool_wave": (70, 235, 255),
        "scope": (255, 40, 195),
        "bolts": [
            (0, 255, 255),
            (255, 40, 195),
            (255, 215, 0),
            (110, 255, 120),
            (255, 95, 40),
            (150, 130, 255),
        ],
    },
    "toxic_acid": {
        "name": "TOXIC ACID",
        "bg": (6, 12, 8),
        "tank_bg": (9, 22, 14),
        "primary": (166, 255, 0),
        "secondary": (0, 255, 204),
        "tertiary": (255, 230, 0),
        "green": (40, 255, 122),
        "pool_fill": (13, 46, 30),
        "pool_border": (57, 255, 20),
        "pool_wave": (140, 255, 77),
        "scope": (166, 255, 0),
        "bolts": [
            (166, 255, 0),
            (0, 255, 204),
            (255, 230, 0),
            (40, 255, 122),
            (0, 212, 255),
        ],
    },
    "vaporwave": {
        "name": "VAPORWAVE",
        "bg": (14, 6, 22),
        "tank_bg": (22, 10, 36),
        "primary": (255, 60, 172),
        "secondary": (0, 229, 212),
        "tertiary": (255, 154, 90),
        "green": (168, 85, 247),
        "pool_fill": (37, 18, 56),
        "pool_border": (0, 229, 212),
        "pool_wave": (255, 122, 217),
        "scope": (0, 229, 212),
        "bolts": [
            (255, 60, 172),
            (0, 229, 212),
            (255, 122, 89),
            (168, 85, 247),
            (255, 209, 102),
        ],
    },
    "crimson": {
        "name": "CRIMSON",
        "bg": (14, 4, 8),
        "tank_bg": (24, 7, 14),
        "primary": (255, 36, 66),
        "secondary": (255, 140, 0),
        "tertiary": (255, 208, 0),
        "green": (255, 79, 163),
        "pool_fill": (48, 11, 20),
        "pool_border": (255, 69, 0),
        "pool_wave": (255, 140, 66),
        "scope": (255, 208, 0),
        "bolts": [
            (255, 36, 66),
            (255, 123, 0),
            (255, 208, 0),
            (255, 79, 163),
            (255, 255, 255),
        ],
    },
}

PALETTE_ORDER = list(PALETTES.keys())


# ---------------------------------------------------------------------------
# Real Linux /proc Telemetry Reader
# ---------------------------------------------------------------------------


@dataclass
class ProcSnapshot:
    pid: int
    name: str
    state: str  # R, S, D, Z, T, I, etc.
    cpu_pct: float
    rss_mb: float
    threads: int


@dataclass
class SystemTelemetry:
    cpu_total_pct: float = 0.0
    cpu_cores_pct: List[float] = field(default_factory=list)
    ram_total_mb: float = 0.0
    ram_used_mb: float = 0.0
    ram_available_mb: float = 0.0
    ram_cached_mb: float = 0.0
    ram_pct: float = 0.0
    swap_total_mb: float = 0.0
    swap_used_mb: float = 0.0
    swap_pct: float = 0.0
    load_1m: float = 0.0
    load_5m: float = 0.0
    load_15m: float = 0.0
    tasks_running: int = 0
    tasks_total: int = 0
    uptime_sec: float = 0.0
    net_rx_kbps: float = 0.0
    net_tx_kbps: float = 0.0
    processes: List[ProcSnapshot] = field(default_factory=list)
    timestamp: float = 0.0


class LinuxProcReader:
    """Reads live CPU, RAM, swap, uptime, loadavg, net I/O, and PID stats from /proc."""

    def __init__(self, proc_root: str = "/proc", max_processes: int = 38) -> None:
        self.proc_root = proc_root
        self.max_processes = max_processes
        try:
            self.page_size = os.sysconf("SC_PAGE_SIZE")
        except (ValueError, OSError, AttributeError):
            self.page_size = 4096

        self._prev_cpu_totals: Dict[str, Tuple[int, int]] = {}
        self._prev_total_ticks: Optional[int] = None
        self._prev_proc_ticks: Dict[int, int] = {}
        self._prev_net_bytes: Optional[Tuple[int, int]] = None
        self._prev_net_time: Optional[float] = None
        self._ncpu = max(1, os.cpu_count() or 1)

    @property
    def available(self) -> bool:
        return os.path.isdir(self.proc_root) and os.path.isfile(
            os.path.join(self.proc_root, "stat")
        )

    def read(self) -> SystemTelemetry:
        now = time.monotonic()
        tel = SystemTelemetry(timestamp=time.time())
        if not self.available:
            return tel

        total_ticks_now = self._read_cpu_stat(tel)
        self._read_meminfo(tel)
        self._read_loadavg(tel)
        self._read_uptime(tel)
        self._read_net_dev(tel, now)
        self._read_processes(tel, total_ticks_now)
        return tel

    def _read_cpu_stat(self, tel: SystemTelemetry) -> int:
        stat_path = os.path.join(self.proc_root, "stat")
        total_all_now = 0
        core_pcts: List[float] = []
        try:
            with open(stat_path, "r", encoding="utf-8", errors="ignore") as f:
                for line in f:
                    if not line.startswith("cpu"):
                        break
                    parts = line.split()
                    if len(parts) < 5:
                        continue
                    key = parts[0]
                    vals = [int(x) for x in parts[1:]]
                    idle = vals[3] + (vals[4] if len(vals) > 4 else 0)
                    total = sum(vals)
                    prev = self._prev_cpu_totals.get(key)
                    self._prev_cpu_totals[key] = (total, idle)

                    pct = 0.0
                    if prev is not None:
                        dt = total - prev[0]
                        di = idle - prev[1]
                        if dt > 0:
                            pct = max(0.0, min(100.0, 100.0 * (dt - di) / dt))
                    if key == "cpu":
                        tel.cpu_total_pct = pct
                        total_all_now = total
                    else:
                        core_pcts.append(pct)
        except OSError:
            pass
        tel.cpu_cores_pct = core_pcts
        return total_all_now

    def _read_meminfo(self, tel: SystemTelemetry) -> None:
        info: Dict[str, float] = {}
        try:
            with open(
                os.path.join(self.proc_root, "meminfo"),
                "r",
                encoding="utf-8",
                errors="ignore",
            ) as f:
                for line in f:
                    if ":" not in line:
                        continue
                    k, rest = line.split(":", 1)
                    tokens = rest.strip().split()
                    if tokens:
                        try:
                            info[k] = float(tokens[0]) / 1024.0  # kB -> MB
                        except ValueError:
                            pass
        except OSError:
            return

        total = info.get("MemTotal", 0.0)
        free = info.get("MemFree", 0.0)
        buffers = info.get("Buffers", 0.0)
        cached = info.get("Cached", 0.0)
        avail = info.get("MemAvailable", free + buffers + cached)
        used = max(0.0, total - avail)
        swap_total = info.get("SwapTotal", 0.0)
        swap_free = info.get("SwapFree", 0.0)
        swap_used = max(0.0, swap_total - swap_free)

        tel.ram_total_mb = total
        tel.ram_available_mb = avail
        tel.ram_used_mb = used
        tel.ram_cached_mb = cached + buffers
        tel.ram_pct = (100.0 * used / total) if total > 0 else 0.0
        tel.swap_total_mb = swap_total
        tel.swap_used_mb = swap_used
        tel.swap_pct = (100.0 * swap_used / swap_total) if swap_total > 0 else 0.0

    def _read_loadavg(self, tel: SystemTelemetry) -> None:
        try:
            with open(
                os.path.join(self.proc_root, "loadavg"),
                "r",
                encoding="utf-8",
                errors="ignore",
            ) as f:
                parts = f.read().strip().split()
            if len(parts) >= 4:
                tel.load_1m = float(parts[0])
                tel.load_5m = float(parts[1])
                tel.load_15m = float(parts[2])
                if "/" in parts[3]:
                    r, t = parts[3].split("/", 1)
                    tel.tasks_running = int(r)
                    tel.tasks_total = int(t)
        except (OSError, ValueError):
            pass

    def _read_uptime(self, tel: SystemTelemetry) -> None:
        try:
            with open(
                os.path.join(self.proc_root, "uptime"),
                "r",
                encoding="utf-8",
                errors="ignore",
            ) as f:
                parts = f.read().strip().split()
            if parts:
                tel.uptime_sec = float(parts[0])
        except (OSError, ValueError):
            pass

    def _read_net_dev(self, tel: SystemTelemetry, now: float) -> None:
        rx_non_lo = tx_non_lo = 0
        rx_lo = tx_lo = 0
        saw_non_lo = False
        try:
            with open(
                os.path.join(self.proc_root, "net/dev"),
                "r",
                encoding="utf-8",
                errors="ignore",
            ) as f:
                for line in f.readlines()[2:]:
                    if ":" not in line:
                        continue
                    iface, data = line.split(":", 1)
                    iface = iface.strip()
                    cols = data.split()
                    if len(cols) < 10:
                        continue
                    rx, tx = int(cols[0]), int(cols[8])
                    if iface == "lo":
                        rx_lo += rx
                        tx_lo += tx
                    else:
                        saw_non_lo = True
                        rx_non_lo += rx
                        tx_non_lo += tx
        except (OSError, ValueError):
            return

        rx_total = rx_non_lo if saw_non_lo else rx_lo
        tx_total = tx_non_lo if saw_non_lo else tx_lo
        if self._prev_net_bytes is not None and self._prev_net_time is not None:
            dt = max(1e-3, now - self._prev_net_time)
            drx = max(0, rx_total - self._prev_net_bytes[0])
            dtx = max(0, tx_total - self._prev_net_bytes[1])
            tel.net_rx_kbps = (drx / 1024.0) / dt
            tel.net_tx_kbps = (dtx / 1024.0) / dt
        self._prev_net_bytes = (rx_total, tx_total)
        self._prev_net_time = now

    def _read_processes(self, tel: SystemTelemetry, total_ticks_now: int) -> None:
        delta_total = 0
        if self._prev_total_ticks is not None and total_ticks_now > self._prev_total_ticks:
            delta_total = total_ticks_now - self._prev_total_ticks
        if total_ticks_now > 0:
            self._prev_total_ticks = total_ticks_now

        alive_pids: set[int] = set()
        snaps: List[ProcSnapshot] = []
        try:
            entries = os.listdir(self.proc_root)
        except OSError:
            return

        for entry in entries:
            if not entry.isdigit():
                continue
            pid = int(entry)
            pdir = os.path.join(self.proc_root, entry)
            try:
                with open(
                    os.path.join(pdir, "stat"),
                    "r",
                    encoding="utf-8",
                    errors="ignore",
                ) as f:
                    raw = f.read().strip()
                lp = raw.find("(")
                rp = raw.rfind(")")
                if lp == -1 or rp == -1 or rp <= lp:
                    continue
                comm = raw[lp + 1 : rp][:22]
                fields = raw[rp + 2 :].split()
                if len(fields) < 22:
                    continue
                state = fields[0]
                utime = int(fields[11])
                stime = int(fields[12])
                threads = max(1, int(fields[17]))
                rss_pages = int(fields[21])
                rss_mb = (rss_pages * self.page_size) / (1024.0 * 1024.0)
                proc_ticks = utime + stime
                prev_ticks = self._prev_proc_ticks.get(pid)
                self._prev_proc_ticks[pid] = proc_ticks
                alive_pids.add(pid)

                cpu_pct = 0.0
                if prev_ticks is not None and delta_total > 0 and proc_ticks >= prev_ticks:
                    cpu_pct = min(
                        100.0 * self._ncpu,
                        100.0 * self._ncpu * (proc_ticks - prev_ticks) / delta_total,
                    )

                snaps.append(
                    ProcSnapshot(
                        pid=pid,
                        name=comm,
                        state=state,
                        cpu_pct=cpu_pct,
                        rss_mb=rss_mb,
                        threads=threads,
                    )
                )
            except (OSError, ValueError, ProcessLookupError):
                continue

        # Prune dead PIDs from tick cache
        for old_pid in list(self._prev_proc_ticks.keys()):
            if old_pid not in alive_pids:
                del self._prev_proc_ticks[old_pid]

        # Rank active CPU hogs, zombies, and heavy RAM beasts first
        snaps.sort(
            key=lambda p: (
                25.0 if p.state == "R" else (40.0 if p.state == "Z" else 0.0)
            )
            + p.cpu_pct * 8.0
            + math.sqrt(max(0.0, p.rss_mb)) * 2.2,
            reverse=True,
        )
        tel.processes = snaps[: self.max_processes]


def format_uptime(sec: float) -> str:
    s = int(max(0.0, sec))
    d, s = divmod(s, 86400)
    h, s = divmod(s, 3600)
    m, s = divmod(s, 60)
    if d > 0:
        return f"{d}d {h:02d}:{m:02d}:{s:02d}"
    return f"{h:02d}:{m:02d}:{s:02d}"


def telemetry_to_dict(tel: SystemTelemetry) -> dict:
    return {
        "timestamp": round(tel.timestamp, 3),
        "cpu_total_pct": round(tel.cpu_total_pct, 2),
        "cpu_cores_pct": [round(c, 1) for c in tel.cpu_cores_pct],
        "ram_total_mb": round(tel.ram_total_mb, 1),
        "ram_used_mb": round(tel.ram_used_mb, 1),
        "ram_pct": round(tel.ram_pct, 2),
        "swap_pct": round(tel.swap_pct, 2),
        "load_avg": [round(tel.load_1m, 2), round(tel.load_5m, 2), round(tel.load_15m, 2)],
        "tasks": f"{tel.tasks_running}/{tel.tasks_total}",
        "uptime_sec": round(tel.uptime_sec, 1),
        "net_rx_kbps": round(tel.net_rx_kbps, 2),
        "net_tx_kbps": round(tel.net_tx_kbps, 2),
        "top_processes": [
            {
                "pid": p.pid,
                "name": p.name,
                "state": p.state,
                "cpu_pct": round(p.cpu_pct, 2),
                "rss_mb": round(p.rss_mb, 1),
                "threads": p.threads,
            }
            for p in tel.processes[:12]
        ],
    }


# ---------------------------------------------------------------------------
# Terrarium Physics & Entities
# ---------------------------------------------------------------------------


@dataclass
class Critter:
    pid: int
    name: str
    state: str
    cpu_pct: float
    rss_mb: float
    threads: int
    x: float
    y: float
    vx: float
    vy: float
    radius: float
    phase: float
    color_idx: int
    pulse: float = 0.0
    being_dragged: bool = False
    flash: float = 0.0


@dataclass
class PacketStreak:
    x: float
    y: float
    vx: float
    vy: float
    is_tx: bool
    life: float
    max_life: float
    size: float


@dataclass
class Bubble:
    x: float
    y: float
    r: float
    vy: float
    wobble: float


@dataclass
class DropParticle:
    x: float
    y: float
    vx: float
    vy: float
    r: float
    color: Tuple[int, int, int]
    life: float


@dataclass
class TacoPellet:
    x: float
    y: float
    vx: float
    vy: float
    rot: float
    vrot: float
    life: float


@dataclass
class LightningArc:
    points: List[Tuple[float, float]]
    color: Tuple[int, int, int]
    life: float
    width: int


def make_lightning(
    p1: Tuple[float, float], p2: Tuple[float, float], segs: int = 7, jitter: float = 18.0
) -> List[Tuple[float, float]]:
    pts = [p1]
    dx = p2[0] - p1[0]
    dy = p2[1] - p1[1]
    dist = max(1.0, math.hypot(dx, dy))
    nx, ny = -dy / dist, dx / dist
    for i in range(1, segs):
        t = i / segs
        fade = 1.0 - abs(t - 0.5) * 1.4
        off = random.uniform(-jitter, jitter) * max(0.3, fade)
        pts.append((p1[0] + dx * t + nx * off, p1[1] + dy * t + ny * off))
    pts.append(p2)
    return pts


# ---------------------------------------------------------------------------
# Optional Procedural Glitch Synth (silent fallback if numpy/audio absent)
# ---------------------------------------------------------------------------


class OptionalGlitchSynth:
    def __init__(self, pygame_mod) -> None:
        self.enabled = False
        self.ready = False
        self.sounds: Dict[str, object] = {}
        try:
            import numpy as np  # type: ignore

            pygame_mod.mixer.pre_init(22050, -16, 1, 512)
            pygame_mod.mixer.init()
            sr = 22050

            def mk(duration: float, fn):
                t = np.linspace(0, duration, int(sr * duration), endpoint=False)
                wave = np.clip(fn(t), -1.0, 1.0)
                pcm = (wave * 11000).astype(np.int16)
                return pygame_mod.sndarray.make_sound(pcm)

            self.sounds["boing"] = mk(
                0.14, lambda t: np.sin(2 * np.pi * (240 + 480 * t) * t) * np.exp(-16 * t)
            )
            self.sounds["zap"] = mk(
                0.08, lambda t: np.sign(np.sin(2 * np.pi * (920 - 6500 * t) * t)) * np.exp(-26 * t)
            )
            self.sounds["splash"] = mk(
                0.16, lambda t: (np.random.rand(len(t)) * 2 - 1) * np.exp(-14 * t) * 0.6
            )
            self.ready = True
            self.enabled = True
        except Exception:
            self.ready = False
            self.enabled = False

    def play(self, name: str) -> None:
        if self.ready and self.enabled and name in self.sounds:
            try:
                self.sounds[name].play()  # type: ignore[attr-defined]
            except Exception:
                pass


# ---------------------------------------------------------------------------
# Main Pygame Terrarium App
# ---------------------------------------------------------------------------


def run_terrarium(args: argparse.Namespace) -> int:
    try:
        import pygame
    except ImportError:
        print(
            "pygame is not installed. Install it with: pip install pygame\n"
            "(Tip: run with --dump to test live Linux /proc parsing without a GUI!)",
            file=sys.stderr,
        )
        return 1

    reader = LinuxProcReader(max_processes=args.max_entities)
    if not reader.available:
        print(
            "Warning: /proc/stat not found — running on non-Linux OS or restricted container.",
            file=sys.stderr,
        )

    udp_sock: Optional[socket.socket] = None
    udp_target: Optional[Tuple[str, int]] = None
    if args.udp:
        try:
            host, port_s = args.udp.rsplit(":", 1)
            udp_target = (host, int(port_s))
            udp_sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            print(f"Streaming /proc JSON telemetry via UDP to {host}:{udp_target[1]}")
        except ValueError:
            print(f"Invalid --udp value '{args.udp}', expected host:port", file=sys.stderr)
            return 2

    pygame.init()
    synth = OptionalGlitchSynth(pygame)
    width, height = 1220, 760
    screen = pygame.display.set_mode((width, height), pygame.RESIZABLE)
    pygame.display.set_caption("CLUSTER FLUX // /proc Neon Terrarium")
    clock = pygame.time.Clock()

    font_title = pygame.font.SysFont("monospace", 20, bold=True)
    font_hud = pygame.font.SysFont("monospace", 14, bold=True)
    font_small = pygame.font.SysFont("monospace", 12)
    font_tiny = pygame.font.SysFont("monospace", 11)

    palette_idx = PALETTE_ORDER.index(args.palette) if args.palette in PALETTE_ORDER else 0
    show_labels = not args.no_labels
    trails_enabled = False
    frozen = False
    overdrive_timer = 0.0
    rain_timer = 0.0
    yoyo_active = False

    critters: Dict[int, Critter] = {}
    packets: List[PacketStreak] = []
    bubbles: List[Bubble] = []
    drops: List[DropParticle] = []
    tacos: List[TacoPellet] = []
    arcs: List[LightningArc] = []
    scope_history: deque[float] = deque([0.0] * 140, maxlen=140)

    # Yo-Yo physics state
    yoyo_x = width * 0.5
    yoyo_y = 140.0
    yoyo_vx = 0.0
    yoyo_vy = 0.0
    yoyo_bonks = 0

    dragged_pid: Optional[int] = None
    inspected_pid: Optional[int] = None
    last_mouse = (0.0, 0.0)
    mouse_pos = (0.0, 0.0)

    # Prime /proc baseline twice so first displayed delta is real
    tel = reader.read()
    time.sleep(0.12)
    tel = reader.read()
    poll_accum = 0.0
    udp_accum = 0.0
    sim_time = 0.0
    trail_surface = pygame.Surface((width, height), pygame.SRCALPHA)

    def tank_rect(w: int, h: int) -> pygame.Rect:
        return pygame.Rect(28, 86, max(200, w - 56), max(200, h - 134))

    def pool_surface_y(rect: pygame.Rect, ram_pct: float) -> float:
        frac = max(0.14, min(0.56, 0.14 + (ram_pct / 100.0) * 0.42))
        return rect.bottom - rect.height * frac

    def sync_critters(snapshot: SystemTelemetry, rect: pygame.Rect) -> None:
        seen = set()
        for idx, p in enumerate(snapshot.processes):
            seen.add(p.pid)
            radius = max(12.0, min(46.0, 11.0 + math.sqrt(max(0.0, p.rss_mb)) * 1.45))
            if p.pid in critters:
                c = critters[p.pid]
                c.name = p.name
                c.state = p.state
                c.cpu_pct = p.cpu_pct
                c.rss_mb = p.rss_mb
                c.threads = p.threads
                c.radius += (radius - c.radius) * 0.25
            else:
                speed = 28.0 + min(180.0, p.cpu_pct * 3.5)
                ang = random.uniform(0, math.tau)
                critters[p.pid] = Critter(
                    pid=p.pid,
                    name=p.name,
                    state=p.state,
                    cpu_pct=p.cpu_pct,
                    rss_mb=p.rss_mb,
                    threads=p.threads,
                    x=random.uniform(rect.left + 40, rect.right - 40),
                    y=random.uniform(rect.top + 40, rect.bottom - 140),
                    vx=math.cos(ang) * speed,
                    vy=math.sin(ang) * speed,
                    radius=radius,
                    phase=random.uniform(0, math.tau),
                    color_idx=idx % 6,
                    flash=1.0,
                )
        for old_pid in list(critters.keys()):
            if old_pid not in seen and old_pid != dragged_pid:
                del critters[old_pid]

    rect = tank_rect(width, height)
    sync_critters(tel, rect)

    # Seed starter ambient bubbles
    for _ in range(28):
        bubbles.append(
            Bubble(
                x=random.uniform(rect.left + 12, rect.right - 12),
                y=random.uniform(rect.bottom - 180, rect.bottom - 8),
                r=random.uniform(2.0, 6.5),
                vy=random.uniform(22.0, 68.0),
                wobble=random.uniform(0.0, math.tau),
            )
        )

    def spawn_splash(x: float, y: float, color: Tuple[int, int, int], count: int = 8) -> None:
        for _ in range(count):
            drops.append(
                DropParticle(
                    x=x + random.uniform(-10, 10),
                    y=y,
                    vx=random.uniform(-110, 110),
                    vy=random.uniform(-220, -60),
                    r=random.uniform(2.0, 5.0),
                    color=color,
                    life=random.uniform(0.35, 0.85),
                )
            )

    running = True
    while running:
        dt = min(0.05, clock.tick(args.fps) / 1000.0)
        sim_time += dt
        rect = tank_rect(width, height)
        pal = PALETTES[PALETTE_ORDER[palette_idx]]

        for event in pygame.event.get():
            if event.type == pygame.QUIT:
                running = False
            elif event.type == pygame.VIDEORESIZE:
                width, height = max(640, event.w), max(460, event.h)
                screen = pygame.display.set_mode((width, height), pygame.RESIZABLE)
                trail_surface = pygame.Surface((width, height), pygame.SRCALPHA)
            elif event.type == pygame.KEYDOWN:
                if event.key in (pygame.K_ESCAPE, pygame.K_q):
                    running = False
                elif event.key == pygame.K_p:
                    palette_idx = (palette_idx + 1) % len(PALETTE_ORDER)
                    synth.play("boing")
                elif event.key == pygame.K_t:
                    trails_enabled = not trails_enabled
                    synth.play("boing")
                elif event.key == pygame.K_f:
                    frozen = not frozen
                    synth.play("zap")
                elif event.key == pygame.K_l:
                    show_labels = not show_labels
                elif event.key == pygame.K_y:
                    yoyo_active = not yoyo_active
                    synth.play("boing")
                elif event.key == pygame.K_m:
                    synth.enabled = not synth.enabled
                elif event.key == pygame.K_SPACE:
                    overdrive_timer = 3.2
                    synth.play("zap")
                elif event.key == pygame.K_n:
                    rain_timer = 3.5
                    synth.play("splash")
            elif event.type == pygame.MOUSEMOTION:
                mouse_pos = event.pos
                if dragged_pid is not None and dragged_pid in critters:
                    c = critters[dragged_pid]
                    c.x, c.y = mouse_pos
                    c.vx = (mouse_pos[0] - last_mouse[0]) * 24.0
                    c.vy = (mouse_pos[1] - last_mouse[1]) * 24.0
                last_mouse = mouse_pos
            elif event.type == pygame.MOUSEBUTTONDOWN and event.button == 1:
                mx, my = event.pos
                last_mouse = (mx, my)
                hit = None
                for c in reversed(list(critters.values())):
                    if math.hypot(mx - c.x, my - c.y) <= c.radius + 8:
                        hit = c
                        break
                if hit is not None:
                    dragged_pid = hit.pid
                    inspected_pid = hit.pid
                    hit.being_dragged = True
                    hit.flash = 1.0
                    synth.play("boing")
                else:
                    inspected_pid = None
                    # Click empty tank to splash neon taco packet!
                    tacos.append(
                        TacoPellet(
                            x=mx,
                            y=my,
                            vx=random.uniform(-90, 90),
                            vy=random.uniform(-160, -40),
                            rot=random.uniform(0, math.tau),
                            vrot=random.uniform(-6, 6),
                            life=6.0,
                        )
                    )
                    synth.play("splash")
            elif event.type == pygame.MOUSEBUTTONUP and event.button == 1:
                if dragged_pid is not None and dragged_pid in critters:
                    critters[dragged_pid].being_dragged = False
                dragged_pid = None

        # Poll Linux /proc every ~0.5s
        poll_accum += dt
        if poll_accum >= 0.5:
            poll_accum = 0.0
            tel = reader.read()
            sync_critters(tel, rect)
            # Spawn network packet streaks proportional to real RX/TX KB/s
            rx_count = min(12, int(tel.net_rx_kbps / 6.0) + (1 if tel.net_rx_kbps > 0.4 else 0))
            tx_count = min(12, int(tel.net_tx_kbps / 6.0) + (1 if tel.net_tx_kbps > 0.4 else 0))
            for _ in range(rx_count):
                packets.append(
                    PacketStreak(
                        x=rect.left + 8,
                        y=random.uniform(rect.top + 16, rect.top + 95),
                        vx=random.uniform(260, 560),
                        vy=random.uniform(-22, 22),
                        is_tx=False,
                        life=1.8,
                        max_life=1.8,
                        size=random.uniform(2.5, 5.5),
                    )
                )
            for _ in range(tx_count):
                packets.append(
                    PacketStreak(
                        x=rect.right - 8,
                        y=random.uniform(rect.top + 16, rect.top + 95),
                        vx=random.uniform(-560, -260),
                        vy=random.uniform(-22, 22),
                        is_tx=True,
                        life=1.8,
                        max_life=1.8,
                        size=random.uniform(2.5, 5.5),
                    )
                )

        if udp_sock and udp_target:
            udp_accum += dt
            if udp_accum >= 0.25:
                udp_accum = 0.0
                try:
                    payload = json.dumps(telemetry_to_dict(tel)).encode("utf-8")
                    udp_sock.sendto(payload, udp_target)
                except OSError:
                    pass

        overdrive_timer = max(0.0, overdrive_timer - dt)
        rain_timer = max(0.0, rain_timer - dt)
        cpu_norm = min(1.0, tel.cpu_total_pct / 100.0)
        ram_norm = min(1.0, tel.ram_pct / 100.0)
        chaos = min(1.6, 0.18 + cpu_norm * 0.9 + (0.65 if overdrive_timer > 0 else 0.0))

        # MEEP=FLUX oscilloscope signal driven by live CPU, RAM, and loadavg
        meep_val = (
            math.sin(sim_time * (4.0 + cpu_norm * 14.0)) * (1.2 + cpu_norm * 3.0)
            + math.cos(sim_time * (2.5 + ram_norm * 6.0)) * (0.6 + min(1.8, tel.load_1m * 0.45))
        )
        if overdrive_timer > 0:
            meep_val += random.uniform(-1.5, 1.5)
        scope_history.append(meep_val)

        water_y = pool_surface_y(rect, tel.ram_pct)

        # Spawn packet/taco rain
        if rain_timer > 0 and random.random() < 0.45:
            tacos.append(
                TacoPellet(
                    x=random.uniform(rect.left + 20, rect.right - 20),
                    y=rect.top + 8,
                    vx=random.uniform(-60, 60),
                    vy=random.uniform(80, 180),
                    rot=random.uniform(0, math.tau),
                    vrot=random.uniform(-8, 8),
                    life=5.0,
                )
            )

        # Update critters
        critter_list = list(critters.values())
        if not frozen:
            for c in critter_list:
                c.phase += dt * (2.6 + min(9.0, c.cpu_pct * 0.18) + (4.0 if c.state == "R" else 0.0))
                c.flash = max(0.0, c.flash - dt * 2.5)
                if c.being_dragged:
                    continue

                # Gentle wander + state personality
                if c.state == "Z":
                    c.vx += random.uniform(-45, 45) * dt
                    c.vy += math.sin(c.phase * 2.0) * 60.0 * dt
                elif c.state == "R":
                    c.vx += random.uniform(-180, 180) * dt * (1.0 + chaos * 0.6)
                    c.vy += random.uniform(-180, 180) * dt * (1.0 + chaos * 0.6)
                elif c.state == "D":
                    # Heavy I/O wait sinks slightly toward the RAM pool
                    c.vy += 45.0 * dt
                else:
                    c.vx += math.sin(c.phase * 0.7) * 28.0 * dt
                    c.vy += math.cos(c.phase * 0.9) * 22.0 * dt

                # Slight buoyancy inside RAM Fizz Pool
                if c.y + c.radius > water_y:
                    depth = (c.y + c.radius) - water_y
                    c.vy -= depth * 1.9 * dt
                    c.vx *= 0.988
                    c.vy *= 0.975
                    if abs(c.vy) > 95 and random.random() < 0.08:
                        spawn_splash(c.x, water_y, pal["pool_wave"], count=5)

                # Speed limit scales with process CPU%
                max_spd = 52.0 + min(260.0, c.cpu_pct * 4.8) + (110.0 if overdrive_timer > 0 else 0.0)
                if c.state == "R":
                    max_spd *= 1.35
                spd = math.hypot(c.vx, c.vy)
                if spd > max_spd:
                    scale = max_spd / spd
                    c.vx *= scale
                    c.vy *= scale
                elif spd < 14.0:
                    ang = random.uniform(0, math.tau)
                    c.vx += math.cos(ang) * 18.0
                    c.vy += math.sin(ang) * 18.0

                c.x += c.vx * dt
                c.y += c.vy * dt

                # Glass tank wall bounce
                if c.x - c.radius < rect.left + 6:
                    c.x = rect.left + 6 + c.radius
                    c.vx = abs(c.vx) * 0.92
                elif c.x + c.radius > rect.right - 6:
                    c.x = rect.right - 6 - c.radius
                    c.vx = -abs(c.vx) * 0.92
                if c.y - c.radius < rect.top + 8:
                    c.y = rect.top + 8 + c.radius
                    c.vy = abs(c.vy) * 0.9
                elif c.y + c.radius > rect.bottom - 8:
                    c.y = rect.bottom - 8 - c.radius
                    c.vy = -abs(c.vy) * 0.88

            # Soft repulsion between critters so they boop instead of collapsing
            for i in range(len(critter_list)):
                a = critter_list[i]
                for j in range(i + 1, len(critter_list)):
                    b = critter_list[j]
                    dx, dy = b.x - a.x, b.y - a.y
                    dist = math.hypot(dx, dy)
                    min_d = a.radius + b.radius + 5.0
                    if 0.01 < dist < min_d:
                        nx, ny = dx / dist, dy / dist
                        push = (min_d - dist) * 0.5
                        if not a.being_dragged:
                            a.x -= nx * push * 0.35
                            a.y -= ny * push * 0.35
                            a.vx -= nx * 28.0 * dt
                            a.vy -= ny * 28.0 * dt
                        if not b.being_dragged:
                            b.x += nx * push * 0.35
                            b.y += ny * push * 0.35
                            b.vx += nx * 28.0 * dt
                            b.vy += ny * 28.0 * dt

        # Random lightning arcs between high-CPU or nearby critters
        bolt_chance = 0.02 + cpu_norm * 0.14 + (0.25 if overdrive_timer > 0 else 0.0)
        if len(critter_list) >= 2 and random.random() < bolt_chance:
            a = random.choice(critter_list)
            b = min(
                (x for x in critter_list if x.pid != a.pid),
                key=lambda x: math.hypot(x.x - a.x, x.y - a.y),
            )
            if math.hypot(b.x - a.x, b.y - a.y) < 320:
                arcs.append(
                    LightningArc(
                        points=make_lightning((a.x, a.y), (b.x, b.y), segs=7, jitter=16.0 + chaos * 12.0),
                        color=random.choice(pal["bolts"]),
                        life=random.uniform(0.08, 0.19),
                        width=2 if overdrive_timer <= 0 else 3,
                    )
                )
                a.flash = min(1.0, a.flash + 0.45)

        # Neon Yo-Yo hunting the current #1 CPU hog (purely playful physics!)
        anchor_x, anchor_y = rect.centerx, rect.top + 8
        if yoyo_active and critter_list:
            target = max(critter_list, key=lambda c: c.cpu_pct + (2.0 if c.state == "R" else 0.0))
            tx, ty = target.x, target.y
            if math.hypot(yoyo_x - target.x, yoyo_y - target.y) < target.radius + 18:
                yoyo_bonks += 1
                target.flash = 1.0
                ang = math.atan2(target.y - yoyo_y, target.x - yoyo_x)
                target.vx += math.cos(ang) * 260
                target.vy += math.sin(ang) * 260
                spawn_splash(target.x, target.y, pal["tertiary"], count=9)
                arcs.append(
                    LightningArc(
                        points=make_lightning((yoyo_x, yoyo_y), (target.x, target.y), segs=5, jitter=14.0),
                        color=pal["tertiary"],
                        life=0.14,
                        width=2,
                    )
                )
                synth.play("boing")
        else:
            tx = anchor_x + math.sin(sim_time * 1.4) * 140
            ty = anchor_y + 115 + math.cos(sim_time * 2.2) * 28

        yoyo_vx += (tx - yoyo_x) * (10.0 if yoyo_active else 4.2) * dt
        yoyo_vy += (ty - yoyo_y) * (10.0 if yoyo_active else 4.2) * dt
        yoyo_vx *= 0.90
        yoyo_vy *= 0.90
        yoyo_x += yoyo_vx * dt
        yoyo_y += yoyo_vy * dt

        # Update packets, bubbles, drops, tacos, arcs
        for pkt in packets[:]:
            pkt.x += pkt.vx * dt
            pkt.y += pkt.vy * dt
            pkt.life -= dt
            if pkt.life <= 0 or pkt.x < rect.left or pkt.x > rect.right:
                packets.remove(pkt)

        bubble_rate = 0.08 + ram_norm * 0.45 + cpu_norm * 0.25
        if len(bubbles) < 70 and random.random() < bubble_rate:
            bubbles.append(
                Bubble(
                    x=random.uniform(rect.left + 12, rect.right - 12),
                    y=rect.bottom - 6,
                    r=random.uniform(1.8, 6.2),
                    vy=random.uniform(28.0, 76.0 + cpu_norm * 55.0),
                    wobble=random.uniform(0.0, math.tau),
                )
            )
        for b in bubbles[:]:
            b.y -= b.vy * dt
            b.wobble += dt * 4.0
            b.x += math.sin(b.wobble) * 18.0 * dt
            if b.y < water_y:
                bubbles.remove(b)

        for d in drops[:]:
            d.vy += 420.0 * dt
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.life -= dt
            if d.life <= 0 or d.y > rect.bottom:
                drops.remove(d)

        for tc in tacos[:]:
            tc.vy += 290.0 * dt
            tc.x += tc.vx * dt
            tc.y += tc.vy * dt
            tc.rot += tc.vrot * dt
            tc.life -= dt
            if abs(tc.y - water_y) < 12 and tc.vy > 40:
                spawn_splash(tc.x, water_y, pal["tertiary"], count=6)
                tc.vy *= -0.35
            if tc.life <= 0 or tc.y > rect.bottom + 20:
                tacos.remove(tc)

        for arc in arcs[:]:
            arc.life -= dt
            if arc.life <= 0:
                arcs.remove(arc)

        # ---- RENDER ----
        if trails_enabled:
            trail_surface.fill((*pal["bg"], 36))
            screen.blit(trail_surface, (0, 0))
        else:
            screen.fill(pal["bg"])

        # Terrarium glass background
        pygame.draw.rect(screen, pal["tank_bg"], rect, border_radius=18)

        # Background per-core CPU neon pillars
        if tel.cpu_cores_pct:
            n_cores = len(tel.cpu_cores_pct)
            col_w = (rect.width - 32) / max(1, n_cores)
            for i, pct in enumerate(tel.cpu_cores_pct):
                bar_h = max(6.0, (pct / 100.0) * (rect.height * 0.52))
                bx = rect.left + 16 + i * col_w
                by = rect.bottom - bar_h
                bar_rect = pygame.Rect(int(bx + 2), int(by), max(4, int(col_w - 6)), int(bar_h))
                col = pal["secondary"] if pct > 75 else pal["primary"]
                surf = pygame.Surface((bar_rect.width, bar_rect.height), pygame.SRCALPHA)
                surf.fill((*col, 24))
                screen.blit(surf, bar_rect.topleft)
                pygame.draw.line(
                    screen,
                    col,
                    (bar_rect.left, bar_rect.top),
                    (bar_rect.right, bar_rect.top),
                    2,
                )

        # Network packet streaks across the canopy
        for pkt in packets:
            col = pal["secondary"] if pkt.is_tx else pal["green"]
            tail = -26.0 if pkt.vx > 0 else 26.0
            pygame.draw.line(
                screen, col, (pkt.x, pkt.y), (pkt.x + tail, pkt.y), max(1, int(pkt.size * 0.6))
            )
            pygame.draw.circle(screen, (255, 255, 255), (int(pkt.x), int(pkt.y)), max(2, int(pkt.size * 0.65)))

        # RAM Fizz Pool (sloshing multi-sine waves)
        wave_pts: List[Tuple[int, int]] = [(rect.left + 2, rect.bottom - 2)]
        amp = 5.0 + cpu_norm * 16.0 + (12.0 if overdrive_timer > 0 else 0.0)
        steps = 42
        for i in range(steps + 1):
            t = i / steps
            wx = rect.left + 2 + t * (rect.width - 4)
            wy = (
                water_y
                + math.sin(t * 9.0 + sim_time * (2.6 + cpu_norm * 5.0)) * amp
                + math.cos(t * 16.0 - sim_time * 3.8) * (amp * 0.42)
            )
            wave_pts.append((int(wx), int(max(rect.top + 20, min(rect.bottom - 4, wy)))))
        wave_pts.append((rect.right - 2, rect.bottom - 2))

        pool_surf = pygame.Surface((width, height), pygame.SRCALPHA)
        pygame.draw.polygon(pool_surf, (*pal["pool_fill"], 185), wave_pts)
        screen.blit(pool_surf, (0, 0))
        pygame.draw.lines(screen, pal["pool_wave"], False, wave_pts[1:-1], 3)

        # Bubbles in the RAM pool
        for b in bubbles:
            pygame.draw.circle(
                screen, pal["pool_wave"], (int(b.x), int(b.y)), max(1, int(b.r)), 1
            )

        # Lightning arcs
        for arc in arcs:
            pygame.draw.lines(screen, arc.color, False, arc.points, arc.width)
            pygame.draw.lines(screen, (255, 255, 255), False, arc.points, 1)

        # Tacos / data pellets
        for tc in tacos:
            pts = []
            for k in range(3):
                ang = tc.rot + k * (math.tau / 3.0)
                pts.append((tc.x + math.cos(ang) * 10, tc.y + math.sin(ang) * 10))
            pygame.draw.polygon(screen, pal["tertiary"], pts)
            pygame.draw.polygon(screen, (255, 255, 255), pts, 1)

        # Neon Yo-Yo tether & orb
        pygame.draw.line(
            screen,
            pal["tertiary"] if yoyo_active else pal["primary"],
            (anchor_x, anchor_y),
            (yoyo_x, yoyo_y),
            2,
        )
        pygame.draw.circle(screen, pal["tertiary"], (int(yoyo_x), int(yoyo_y)), 13)
        pygame.draw.circle(screen, pal["bg"], (int(yoyo_x), int(yoyo_y)), 6)
        pygame.draw.circle(screen, (255, 255, 255), (int(yoyo_x), int(yoyo_y)), 13, 2)

        # Roaming Process Critters
        hover_critter: Optional[Critter] = None
        for c in critter_list:
            if math.hypot(mouse_pos[0] - c.x, mouse_pos[1] - c.y) <= c.radius + 7:
                hover_critter = c

            if c.state == "Z":
                base_col = (110, 255, 90)
            elif c.state == "R":
                base_col = pal["secondary"]
            elif c.state == "D":
                base_col = pal["tertiary"]
            else:
                base_col = pal["bolts"][c.color_idx % len(pal["bolts"])]

            if c.flash > 0.15:
                base_col = (
                    min(255, int(base_col[0] + (255 - base_col[0]) * c.flash)),
                    min(255, int(base_col[1] + (255 - base_col[1]) * c.flash)),
                    min(255, int(base_col[2] + (255 - base_col[2]) * c.flash)),
                )

            r = int(c.radius * (1.0 + math.sin(c.phase * 1.4) * (0.07 if c.state == "R" else 0.03)))

            # Wobbly bio-electric tentacles scaled by thread count
            n_tent = min(6, max(2, int(math.log2(c.threads + 1)) + 1))
            for k in range(n_tent):
                ang = c.phase * 0.45 + k * (math.tau / n_tent)
                tx1 = c.x + math.cos(ang) * (r * 0.8)
                ty1 = c.y + math.sin(ang) * (r * 0.8)
                tx2 = c.x + math.cos(ang + math.sin(c.phase + k) * 0.45) * (r + 9)
                ty2 = c.y + math.sin(ang + math.cos(c.phase + k) * 0.45) * (r + 9)
                pygame.draw.line(screen, base_col, (tx1, ty1), (tx2, ty2), 2)

            # Soft outer glow ring + body
            pygame.draw.circle(screen, pal["bg"], (int(c.x), int(c.y)), r)
            pygame.draw.circle(screen, base_col, (int(c.x), int(c.y)), r, 3 if c.state == "R" else 2)
            pygame.draw.circle(screen, base_col, (int(c.x), int(c.y)), max(4, r // 2))

            # Googly neon eyes looking toward velocity
            vmag = max(1.0, math.hypot(c.vx, c.vy))
            look_x, look_y = (c.vx / vmag) * (r * 0.16), (c.vy / vmag) * (r * 0.16)
            eye_sep = max(3.5, r * 0.28)
            for ex in (-eye_sep, eye_sep):
                px = int(c.x + ex + look_x)
                py = int(c.y - r * 0.12 + look_y)
                pygame.draw.circle(screen, (255, 255, 255), (px, py), max(2, r // 6))
                pygame.draw.circle(screen, (10, 10, 20), (px, py), max(1, r // 12))

            if c.pid == inspected_pid:
                pygame.draw.circle(screen, (255, 255, 255), (int(c.x), int(c.y)), r + 6, 1)

            if show_labels:
                lbl = font_tiny.render(f"{c.name[:10]}", True, (230, 245, 255))
                screen.blit(lbl, (int(c.x - lbl.get_width() / 2), int(c.y + r + 5)))

        # Splash drops
        for d in drops:
            pygame.draw.circle(screen, d.color, (int(d.x), int(d.y)), max(1, int(d.r)))

        # Glowing terrarium glass frame
        frame_col = pal["secondary"] if overdrive_timer > 0 else pal["pool_border"]
        pygame.draw.rect(screen, frame_col, rect, 3, border_radius=18)

        # ---- TOP HUD BAR ----
        title = font_title.render("CLUSTER FLUX // /proc TERRARIUM", True, pal["primary"])
        screen.blit(title, (28, 16))
        pal_badge = font_small.render(
            f"[{pal['name']}]  UP {format_uptime(tel.uptime_sec)}  LOAD {tel.load_1m:.2f}/{tel.load_5m:.2f}/{tel.load_15m:.2f}  BONKS {yoyo_bonks}",
            True,
            pal["tertiary"],
        )
        screen.blit(pal_badge, (28, 44))

        stats_line = font_hud.render(
            f"CPU {tel.cpu_total_pct:5.1f}%   RAM {tel.ram_pct:4.1f}% ({tel.ram_used_mb:.0f}/{tel.ram_total_mb:.0f} MB)   "
            f"NET ↓{tel.net_rx_kbps:5.1f} ↑{tel.net_tx_kbps:5.1f} KB/s   PROCS {tel.tasks_running}/{tel.tasks_total}",
            True,
            (235, 245, 255),
        )
        screen.blit(stats_line, (28, 64))

        # Corner MEEP=FLUX Oscilloscope
        scope_rect = pygame.Rect(width - 216, 12, 188, 64)
        pygame.draw.rect(screen, (8, 12, 24), scope_rect, border_radius=8)
        pygame.draw.rect(screen, pal["primary"], scope_rect, 2, border_radius=8)
        if len(scope_history) > 1:
            pts = []
            for i, v in enumerate(scope_history):
                sx = scope_rect.left + 6 + (i / (len(scope_history) - 1)) * (scope_rect.width - 12)
                sy = scope_rect.centery - max(-5.0, min(5.0, v)) / 5.0 * (scope_rect.height * 0.38)
                pts.append((int(sx), int(sy)))
            pygame.draw.lines(screen, pal["scope"], False, pts, 2)
        scope_lbl = font_tiny.render("MEEP=FLUX", True, pal["primary"])
        screen.blit(scope_lbl, (scope_rect.left + 8, scope_rect.top + 4))

        # RAM Waterline Label
        pool_lbl = font_small.render(
            f"RAM FIZZ POOL  {tel.ram_pct:.1f}%  (SWAP {tel.swap_pct:.0f}%)",
            True,
            pal["pool_wave"],
        )
        screen.blit(pool_lbl, (rect.left + 16, max(rect.top + 10, int(water_y) + 10)))

        # Hover / Pinned Process Inspector Card
        focus = hover_critter or (critters.get(inspected_pid) if inspected_pid else None)
        if focus is not None:
            card = pygame.Rect(rect.right - 252, rect.top + 14, 236, 98)
            card_surf = pygame.Surface((card.width, card.height), pygame.SRCALPHA)
            card_surf.fill((8, 12, 26, 224))
            screen.blit(card_surf, card.topleft)
            pygame.draw.rect(screen, pal["secondary"], card, 2, border_radius=10)
            lines = [
                f"PID {focus.pid}  [{focus.state}]",
                f"{focus.name}",
                f"CPU: {focus.cpu_pct:5.1f}%   THR: {focus.threads}",
                f"RSS: {focus.rss_mb:6.1f} MB",
            ]
            for idx_l, txt in enumerate(lines):
                col = pal["tertiary"] if idx_l == 0 else (235, 245, 255)
                screen.blit(font_small.render(txt, True, col), (card.left + 12, card.top + 10 + idx_l * 20))

        # Bottom controls bar
        footer = font_small.render(
            "DRAG: FLING PID  •  CLICK: INSPECT/TACO  •  SPACE: OVERDRIVE  •  Y: YO-YO  •  N: RAIN  •  T: TRAILS  •  F: FREEZE  •  L: LABELS  •  P: PALETTE  •  M: SFX",
            True,
            (150, 185, 220),
        )
        screen.blit(footer, (max(14, (width - footer.get_width()) // 2), height - 30))

        pygame.display.flip()

    if udp_sock:
        udp_sock.close()
    pygame.quit()
    return 0


def parse_args(argv: List[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Cluster Flux — Linux /proc Chaotic Neon Pygame Terrarium"
    )
    parser.add_argument(
        "--palette",
        choices=PALETTE_ORDER,
        default="cyber_neon",
        help="Starting neon palette theme",
    )
    parser.add_argument(
        "--max-entities",
        type=int,
        default=38,
        help="Maximum number of simultaneous process critters",
    )
    parser.add_argument(
        "--fps",
        type=int,
        default=60,
        help="Target Pygame render frame rate",
    )
    parser.add_argument(
        "--no-labels",
        action="store_true",
        help="Start with floating PID name labels hidden (toggle with L)",
    )
    parser.add_argument(
        "--udp",
        type=str,
        default="",
        help="Optional host:port to stream live JSON /proc snapshots over UDP",
    )
    parser.add_argument(
        "--dump",
        action="store_true",
        help="Read live /proc twice and print a JSON snapshot to stdout without opening a GUI",
    )
    return parser.parse_args(argv)


def main(argv: Optional[List[str]] = None) -> int:
    args = parse_args(sys.argv[1:] if argv is None else argv)
    if args.dump:
        reader = LinuxProcReader(max_processes=args.max_entities)
        reader.read()
        time.sleep(0.25)
        tel = reader.read()
        print(json.dumps(telemetry_to_dict(tel), indent=2))
        return 0
    return run_terrarium(args)


if __name__ == "__main__":
    raise SystemExit(main())
