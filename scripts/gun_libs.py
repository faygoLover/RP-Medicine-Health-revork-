"""Кладёт TaCZ, Zero Contact и их зависимости из сборки S5 в libs/guns для игровых тестов (HitGameTests).

python scripts/gun_libs.py
Папка в git не идёт. Есть jar-ы — runGameTestServer берёт их сам, отключить: -Pno_guns=true.
"""
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MODS = ROOT.parent / 'S5 Packs' / 'dist' / 'server' / 'mods'
WANTED = {'tacz': 'tacz-forge-*.jar', 'zerocontact': 'ZeroContact-*.jar', 'geckolib': 'geckolib-forge-*.jar',
          'architectury': 'architectury-*.jar', 'curios': 'curios-forge-*.jar'}

out = ROOT / 'libs' / 'guns'
out.mkdir(parents=True, exist_ok=True)
for name, mask in WANTED.items():
    found = sorted(MODS.glob(mask))
    if len(found) != 1:
        raise SystemExit(f'{mask}: нужен один файл в {MODS}, найдено {len(found)}')
    shutil.copyfile(found[0], out / f'{name}-1.jar')
    print(f'{name}: {found[0].name}')
