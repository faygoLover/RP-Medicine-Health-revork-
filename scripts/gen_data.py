#!/usr/bin/env python3
"""Генерирует ресурсы RP Medicine: датапак по умолчанию (damage_sources, items, item_aliases, mobs),
типы урона и теги, модели и текстуры-заглушки предметов, sounds.json.
Запуск из корня репозитория: python3 scripts/gen_data.py. Сгенерированное коммитится."""
import json, os, struct, sys, zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import foreign_assets  # noqa: E402

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
DATA = os.path.join(ROOT, "data")
ASSETS = os.path.join(ROOT, "assets", "rpmedicine")

def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write("\n")

def ch(min_sev, per, mx):
    return {"min_severity": min_sev, "per_severity": per, "max": mx}

# ---------------------------------------------------------------- типы урона мода
DEATH_TYPES = ["brain_death", "surrender", "gm_kill", "finished"]
for name in DEATH_TYPES:
    write(f"{DATA}/rpmedicine/damage_type/{name}.json",
          {"message_id": f"rpmedicine.{name}", "exhaustion": 0.0, "scaling": "never"})
for tag in ["bypasses_armor", "bypasses_invulnerability", "bypasses_effects", "bypasses_resistance",
            "bypasses_enchantments", "bypasses_shield", "bypasses_cooldown", "no_knockback"]:
    write(f"{DATA}/minecraft/tags/damage_type/{tag}.json",
          {"replace": False, "values": [f"rpmedicine:{n}" for n in DEATH_TYPES]})

# Метка «настоящая смерть» (docs/11_anomalies.md): урон с ней убивает и в режиме «без смерти», если в конфиге
# включено anomaly_true_death. Наполняют другие моды (Zone Artifacts — разрыв Воронки).
write(f"{DATA}/rpmedicine/tags/damage_type/true_death.json", {"replace": False, "values": []})

# ---------------------------------------------------------------- damage_sources
DS = f"{DATA}/rpmedicine/rpmedicine/damage_sources"
rules = {
    # Правило по умолчанию: всё неизвестное — ушиб по точке удара.
    "default": {"wound": "bruise", "location": "hit_point",
                "complications": {"fracture": ch(25, 0.01, 0.4), "open_fracture_fraction": 0.1,
                                  "internal": ch(40, 0.01, 0.3), "concussion": ch(20, 0.02, 0.6)}},
    "arrow": {"priority": 20, "damage_types": ["minecraft:arrow"], "wound": "stab", "location": "hit_point",
              "complications": {"arterial": ch(15, 0.01, 0.25), "internal": ch(5, 0.02, 0.6),
                                "pneumothorax": ch(5, 0.03, 0.7), "fracture": ch(25, 0.01, 0.2)}},
    "trident": {"priority": 20, "damage_types": ["minecraft:trident"], "wound": "stab", "location": "hit_point",
                "complications": {"arterial": ch(15, 0.015, 0.35), "internal": ch(5, 0.02, 0.6),
                                  "pneumothorax": ch(5, 0.03, 0.7), "fracture": ch(25, 0.01, 0.3)}},
    "melee_blade": {"priority": 30, "damage_types": ["minecraft:player_attack", "minecraft:mob_attack", "minecraft:mob_attack_no_aggro"],
                    "attacker_items": ["#minecraft:swords", "#minecraft:axes"], "wound": "cut", "location": "hit_point",
                    "complications": {"arterial": ch(20, 0.01, 0.3), "internal": ch(30, 0.01, 0.3),
                                      "fracture": ch(35, 0.01, 0.25), "open_fracture_fraction": 0.5,
                                      "pneumothorax": ch(30, 0.01, 0.2)}},
    "melee_pierce": {"priority": 31, "damage_types": ["minecraft:player_attack", "minecraft:mob_attack"],
                     "attacker_items": ["minecraft:trident"], "wound": "stab", "location": "hit_point",
                     "complications": {"arterial": ch(15, 0.01, 0.3), "internal": ch(5, 0.02, 0.6), "pneumothorax": ch(5, 0.03, 0.6)}},
    "bite": {"priority": 25, "damage_types": ["minecraft:mob_attack", "minecraft:mob_attack_no_aggro"],
             "attacker_entities": ["#rpmedicine:biting_mobs"], "wound": "bite", "location": "hit_point",
             "complications": {"arterial": ch(25, 0.01, 0.2), "fracture": ch(30, 0.01, 0.2)}},
    "melee_blunt": {"priority": 10, "damage_types": ["minecraft:player_attack", "minecraft:mob_attack", "minecraft:mob_attack_no_aggro"],
                    "wound": "bruise", "location": "hit_point",
                    "complications": {"fracture": ch(15, 0.012, 0.45), "open_fracture_fraction": 0.1,
                                      "internal": ch(25, 0.012, 0.4), "concussion": ch(10, 0.03, 0.8)}},
    "sting": {"priority": 20, "damage_types": ["minecraft:sting"], "wound": "stab", "location": "hit_point", "severity_multiplier": 0.5},
    "thorns": {"priority": 20, "damage_types": ["minecraft:thorns"], "wound": "cut", "location": "random", "severity_multiplier": 0.6},
    "fall": {"priority": 20, "damage_types": ["minecraft:fall", "minecraft:stalagmite"], "wound": "bruise", "location": "fall",
             "high_fall_damage": 10,
             "complications": {"fracture": ch(8, 0.025, 0.85), "open_fracture_fraction": 0.2,
                               "internal": ch(15, 0.015, 0.5), "concussion": ch(10, 0.03, 0.8)}},
    "head_blow": {"priority": 20, "damage_types": ["minecraft:falling_anvil", "minecraft:falling_block", "minecraft:falling_stalactite", "minecraft:fly_into_wall"],
                  "wound": "bruise", "location": "head",
                  "complications": {"concussion": ch(5, 0.04, 1.0), "arterial": ch(40, 0.005, 0.1)}},
    "explosion": {"priority": 20, "damage_types": ["#minecraft:is_explosion", "minecraft:fireworks"], "wound": "shrapnel", "location": "explosion",
                  "complications": {"foreign_body": dict(ch(5, 0.03, 0.9), count_min=1, count_max=3),
                                    "fracture": ch(15, 0.015, 0.5), "open_fracture_fraction": 0.4,
                                    "arterial": ch(20, 0.01, 0.25), "internal": ch(15, 0.015, 0.5),
                                    "pneumothorax": ch(15, 0.01, 0.3), "concussion": dict(ch(0, 0.05, 1.0), amount_per_severity=3.0)}},
    "thrown": {"priority": 20, "damage_types": ["minecraft:mob_projectile", "minecraft:thrown"], "wound": "bruise", "location": "hit_point",
               "complications": {"concussion": ch(10, 0.02, 0.5)}},
    "fire": {"priority": 20, "damage_types": ["minecraft:in_fire", "minecraft:on_fire", "minecraft:hot_floor"], "wound": "burn", "location": "fire"},
    "lava": {"priority": 21, "damage_types": ["minecraft:lava"], "wound": "burn", "location": "lava"},
    "lightning": {"priority": 21, "damage_types": ["minecraft:lightning_bolt"], "wound": "burn", "location": "random",
                  "complications": {"concussion": ch(0, 0.05, 1.0)}},
    "fireball": {"priority": 21, "damage_types": ["minecraft:fireball", "minecraft:unattributed_fireball", "minecraft:wither_skull"],
                 "wound": "burn", "location": "hit_point"},
    "plants": {"priority": 20, "damage_types": ["minecraft:cactus", "minecraft:sweet_berry_bush"], "wound": "stab", "location": "legs",
               "severity_multiplier": 0.4},
    "freeze": {"priority": 20, "damage_types": ["minecraft:freeze"], "wound": "bruise", "location": "random", "severity_multiplier": 0.3},
    "cramming": {"priority": 20, "damage_types": ["minecraft:cramming"], "wound": "bruise", "location": "chest",
                 "complications": {"fracture": ch(10, 0.02, 0.5), "internal": ch(10, 0.01, 0.3)}},
    "sonic_boom": {"priority": 20, "damage_types": ["minecraft:sonic_boom"], "wound": "bruise", "location": "chest",
                   "complications": {"internal": ch(0, 0.03, 1.0), "concussion": ch(0, 0.05, 1.0), "fracture": ch(10, 0.02, 0.6)}},
    # Без ран: прямо на физиологию.
    "drown": {"priority": 20, "damage_types": ["minecraft:drown"], "wound": "none", "physiology": {"spo2_per_damage": 2}},
    "suffocation": {"priority": 20, "damage_types": ["minecraft:in_wall"], "wound": "none", "physiology": {"spo2_per_damage": 4}},
    # Голод не убивает (RP Culinary: «нет сил» и обмороки) — ванильный голодный урон ничего не делает.
    "starve": {"priority": 20, "damage_types": ["minecraft:starve"], "wound": "none", "physiology": {}},
    "magic": {"priority": 20, "damage_types": ["minecraft:magic", "minecraft:indirect_magic", "minecraft:dragon_breath"],
              "wound": "none", "physiology": {"brain_per_damage": 0.5}},
    "wither": {"priority": 20, "damage_types": ["minecraft:wither"], "wound": "none", "physiology": {"brain_per_damage": 1}},
    # Пули, которые пришли не через TaCZ или без события (запасной путь).
    "bullet_fallback": {"priority": 15, "damage_types": ["tacz:bullet", "tacz:bullet_ignore_armor", "tacz:bullet_void",
                                                          "tacz:bullet_void_ignore_armor", "zerocontact:zc_damage"],
                        "wound": "gunshot", "location": "hit_point",
                        "complications": {"arterial": ch(15, 0.012, 0.35), "internal": ch(5, 0.02, 0.7),
                                          "pneumothorax": ch(5, 0.03, 0.8), "fracture": ch(15, 0.015, 0.6),
                                          "open_fracture_fraction": 0.6, "foreign_body": dict(ch(0, 0.0, 0.35), count_min=1, count_max=1)}},
    # Прочие снаряды модов (Superb Warfare и т.п.) — как пуля, по точке попадания.
    "projectile_fallback": {"priority": 5, "damage_types": ["#minecraft:is_projectile"], "wound": "gunshot", "location": "hit_point",
                            "complications": {"arterial": ch(15, 0.01, 0.3), "internal": ch(5, 0.02, 0.6),
                                              "pneumothorax": ch(5, 0.03, 0.6), "fracture": ch(15, 0.015, 0.5),
                                              "foreign_body": dict(ch(0, 0.0, 0.3), count_min=1, count_max=1)}},
    # TaCZ + Zero Contact: исход попадания (п. 3.4 ТЗ). Без damage_types — к ним обращаются по id.
    "gun/penetration": {"wound": "gunshot", "location": "hit_point",
                        "complications": {"arterial": ch(15, 0.012, 0.35), "internal": ch(5, 0.02, 0.7),
                                          "pneumothorax": ch(5, 0.03, 0.8), "fracture": ch(15, 0.015, 0.6),
                                          "open_fracture_fraction": 0.6,
                                          "foreign_body": dict(ch(0, 0.0, 0.35), count_min=1, count_max=1)}},
    "gun/plate": {"wound": "bruise", "location": "hit_point",
                  "complications": {"fracture": ch(10, 0.02, 0.5), "internal": ch(15, 0.01, 0.2)}},
    "gun/plate_heavy": {"wound": "bruise", "location": "hit_point",
                        "complications": {"fracture": ch(10, 0.02, 0.5), "internal": ch(15, 0.01, 0.2)}},
    "gun/ricochet": {"wound": "bruise", "location": "hit_point"},
    # Пневматика S5 Guns (стальной шарик, S5 Guns/docs/air_rifle.md): без артерии, внутреннего, пневмоторакса и
    # переломов. Синяк; потяжелее (airgun_open_severity) - неглубокая колотая, шарик под кожей около 10 %.
    "gun/airgun": {"wound": "bruise", "location": "hit_point"},
    "gun/airgun_open": {"wound": "stab", "location": "hit_point", "severity_multiplier": 0.7,
                        "complications": {"foreign_body": dict(ch(0, 0.0, 0.1), count_min=1, count_max=1)}},
    "gun/helmet": {"wound": "bruise", "location": "hit_point"},
}
# Осложнения для команды /rpmedicine injure по типу раны.
cmd = {
    "bruise": rules["melee_blunt"]["complications"], "cut": rules["melee_blade"]["complications"],
    "stab": rules["arrow"]["complications"], "gunshot": rules["gun/penetration"]["complications"],
    "shrapnel": rules["explosion"]["complications"], "burn": {}, "bite": rules["bite"]["complications"], "frostbite": {},
}
for t, c in cmd.items():
    rules[f"command/{t}"] = {"wound": t, "location": "hit_point", "complications": c}
for name, r in rules.items():
    write(f"{DS}/{name}.json", r)

# ---------------------------------------------------------------- датапаки баллистики: патроны и броня (docs/20_hit_design.md)
AMMO_DEFAULTS = {
    "s5guns:steel_bb": {"penetration_class": 0, "flesh_factor": 1.0, "airgun": True},
}
write(f"{DATA}/rpmedicine/rpmedicine/ammo/defaults.json", {"entries": AMMO_DEFAULTS})

def _armor_entry(cls, ric, pen, blunt, dur, zones):
    return {"armor_class": cls, "ricochet_mult": ric, "penetrate_mult": pen,
            "blunt_mult": blunt, "can_ricochet": cls >= 3, "durability": dur, "zones": zones}

MARBLEDS_ARMOR = {
    "marbledsarsenal:helmet_cm7m_gas_mask": _armor_entry(6, 0.35, 0.70, 0.32, 192, ["head"]),
    "marbledsarsenal:un_helmet_cm7m_gas_mask": _armor_entry(6, 0.35, 0.70, 0.32, 192, ["head"]),
    "marbledsarsenal:olive_helmet_cm7m_gas_mask": _armor_entry(6, 0.35, 0.70, 0.32, 192, ["head"]),
    "marbledsarsenal:swat_armor_helmet": _armor_entry(6, 0.35, 0.70, 0.32, 192, ["head"]),
    "marbledsarsenal:swat_armor_chestplate": _armor_entry(6, 0.35, 0.98, 0.20, 144, ["torso", "shoulders"]),
    "marbledsarsenal:swat_armor_leggings": _armor_entry(6, 0.35, 0.98, 0.20, 144, ["legs"]),
    "marbledsarsenal:swat_armor_boots": _armor_entry(6, 0.35, 0.98, 0.20, 144, ["feet"]),
    "marbledsarsenal:combat_helmet": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:un_combat_helmet": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:olive_combat_helmet": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:medical_combat_helmet": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:helmet_cm6m_gas_mask": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:un_helmet_cm6m_gas_mask": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:olive_helmet_cm6m_gas_mask": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:helmet_cm8m_gas_mask": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:un_helmet_cm8m_gas_mask": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:olive_helmet_cm8m_gas_mask": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:winter_military_armor_helmet": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:desert_military_armor_helmet": _armor_entry(4, 0.35, 0.95, 0.55, 192, ["head"]),
    "marbledsarsenal:black_plate_carrier_light": _armor_entry(3, 0.20, 0.87, 0.20, 288, ["torso"]),
    "marbledsarsenal:olive_plate_carrier_light": _armor_entry(3, 0.20, 0.87, 0.20, 288, ["torso"]),
    "marbledsarsenal:black_plate_carrier_heavy": _armor_entry(5, 0.15, 0.85, 0.33, 288, ["torso"]),
    "marbledsarsenal:olive_plate_carrier_heavy": _armor_entry(5, 0.15, 0.85, 0.33, 288, ["torso"]),
    "marbledsarsenal:winter_military_armor_chestplate": _armor_entry(4, 0.20, 0.90, 0.30, 192, ["torso", "shoulders"]),
    "marbledsarsenal:desert_military_armor_chestplate": _armor_entry(4, 0.20, 0.90, 0.30, 192, ["torso", "shoulders"]),
    "marbledsarsenal:winter_military_armor_leggings": _armor_entry(2, 0.35, 1.0, 0.50, 96, ["legs"]),
    "marbledsarsenal:winter_military_armor_boots": _armor_entry(2, 0.35, 1.0, 0.50, 96, ["feet"]),
    "marbledsarsenal:desert_military_armor_leggings": _armor_entry(2, 0.35, 1.0, 0.50, 96, ["legs"]),
    "marbledsarsenal:desert_military_armor_boots": _armor_entry(2, 0.35, 1.0, 0.50, 96, ["feet"]),
    "marbledsarsenal:riot_armor_helmet": _armor_entry(3, 0.35, 1.0, 0.60, 144, ["head"]),
    "marbledsarsenal:riot_armor_chestplate": _armor_entry(3, 0.35, 1.0, 0.40, 144, ["torso", "shoulders"]),
    "marbledsarsenal:riot_armor_leggings": _armor_entry(2, 0.35, 1.0, 0.50, 96, ["legs"]),
    "marbledsarsenal:riot_armor_boots": _armor_entry(2, 0.35, 1.0, 0.50, 96, ["feet"]),
    "marbledsarsenal:olive_juggernaut_armor_helmet": _armor_entry(9, 0.35, 0.84, 0.33, 288, ["head"]),
    "marbledsarsenal:black_juggernaut_armor_helmet": _armor_entry(9, 0.35, 0.84, 0.33, 288, ["head"]),
    "marbledsarsenal:olive_juggernaut_armor_chestplate": _armor_entry(7, 0.15, 0.80, 0.08, 288, ["torso", "shoulders"]),
    "marbledsarsenal:black_juggernaut_armor_chestplate": _armor_entry(7, 0.15, 0.80, 0.08, 288, ["torso", "shoulders"]),
    "marbledsarsenal:olive_juggernaut_armor_leggings": _armor_entry(6, 0.35, 0.90, 0.20, 192, ["legs"]),
    "marbledsarsenal:olive_juggernaut_armor_boots": _armor_entry(6, 0.35, 0.90, 0.20, 192, ["feet"]),
    "marbledsarsenal:black_juggernaut_armor_leggings": _armor_entry(6, 0.35, 0.90, 0.20, 192, ["legs"]),
    "marbledsarsenal:black_juggernaut_armor_boots": _armor_entry(6, 0.35, 0.90, 0.20, 192, ["feet"]),
}
write(f"{DATA}/rpmedicine/rpmedicine/armor/marbledsarsenal.json", {"entries": MARBLEDS_ARMOR})
if "--ballistics-only" in sys.argv:
    sys.exit(0)

# ---------------------------------------------------------------- items
ITEMS = [
    # предмет, действие, секунды, мин. уровень, тратится
    ("bandage", "bandage", 4, 0, True), ("pressure_dressing", "pressure_dressing", 5, 0, True),
    ("hemostatic_gauze", "hemostatic", 6, 1, True), ("tourniquet", "tourniquet", 3, 0, True),
    ("esmarch", "esmarch", 4, 0, True), ("splint", "splint", 8, 1, True),
    ("occlusive_dressing", "occlusive", 4, 1, True), ("decompression_needle", "needle", 5, 3, True),
    ("painkillers", "painkiller", 2, 0, True), ("morphine", "morphine", 2, 1, True),
    ("inhaler", "inhaler", 2, 0, True),
    ("adrenaline", "adrenaline", 2, 2, True), ("txa", "txa", 2, 2, True), ("stabilization_kit", "stabilize", 8, 2, True),
("saline", "saline", 10, 2, True), ("iv_catheter", "catheter", 6, 2, True),
    ("ammonia", "ammonia", 1, 0, True), ("airway", "airway", 4, 2, True),
    ("ambu_bag", "ambu", 1, 2, False), ("defibrillator", "defibrillator", 6, 1, True),
    ("pulse_oximeter", "pulse_oximeter", 2, 0, False), ("tonometer", "tonometer", 6, 1, False),
    # второй этап
    ("empty_blood_bag", "blood_collect", 30, 3, True), ("blood_bag", "blood_bag", 10, 3, True),
    ("stethoscope", "stethoscope", 4, 2, False), ("thermometer", "thermometer", 5, 0, False),
    ("portable_scanner", "scanner", 6, 4, False), ("hemoanalyzer", "hemoanalyzer", 10, 4, False),
    # Пробирка крови — только ланцетом (замечание 06.10); шприц — для набора из флакона.
    ("lancet", "blood_sample", 3, 1, True),
    # Предметы LR Tactical (посмотреть): АИ-2 — обезболивающее, CMS и Surv12 — хирургические наборы.
    ("lr_ai2", "painkiller", 3, 0, True), ("lr_cms", "surgical_kit", 13, 4, True), ("lr_surv12", "surgical_kit", 8, 4, True),
    ("surgical_tweezers", "tweezers", 8, 4, False), ("suture_kit", "suture", 10, 3, True), ("scissors", "scissors", 3, 0, False),
    # третий этап
    ("endotracheal_tube", "intubate", 6, 6, True),
    # хирургия (третий этап, п. 4)
    ("scalpel", "incise", 5, 7, False), ("hemostat", "clamp", 3, 7, False), ("retractor", "retract", 3, 7, False),
    ("vascular_suture", "vessel_suture", 12, 8, True), ("surgical_drill", "osteosynthesis", 15, 8, False),
    ("chest_drain", "drain", 10, 7, True),
    # ампутация и протезы (п. 6)
    ("bone_saw", "amputate", 12, 8, False), ("prosthetic_foot", "install_prosthesis", 8, 7, True),
    ("peg_leg", "install_prosthesis", 8, 7, True), ("prosthetic_hook", "install_prosthesis", 8, 7, True),
    ("mannequin_leg", "install_prosthesis", 8, 7, True), ("mannequin_arm", "install_prosthesis", 8, 7, True),
    ("mechanical_leg", "install_prosthesis", 10, 8, True), ("mechanical_arm", "install_prosthesis", 10, 8, True),
    ("modern_leg", "install_prosthesis", 14, 9, True), ("modern_arm", "install_prosthesis", 14, 9, True),
    ("prosthetic_cover", "install_prosthesis", 4, 0, True), ("prosthetic_sleeve", "install_prosthesis", 4, 0, True),
    # органы и конечности вне тела (п. 7)
    ("organ_container", "organ_remove", 15, 9, True), ("organ", "transplant", 20, 10, True), ("severed_limb", "reattach", 25, 10, True),
    # диабет (п. 8)
    ("glucometer", "glucometer", 3, 0, False),
]
for item, action, sec, lvl, consume in ITEMS:
    write(f"{DATA}/rpmedicine/rpmedicine/items/{item}.json",
          {"item": f"rpmedicine:{item}", "action": action, "seconds": sec, "min_level": lvl, "consume": consume})


# ---------------------------------------------------------------- препараты (второй этап, п. 6)
def eff(effect, strength, delay, duration):
    return {"effect": effect, "strength": strength, "delay": delay, "duration": duration}
H = 3600
DRUGS = {
    "paracetamol": {"form": "pill", "min_level": 0, "effects": [eff("analgesia", 12, 60, 30 * 60), eff("antipyretic", 0.7, 300, 4 * H)],
                    "dose": {"limit": 4, "window_hours": 24},
                    "overdose": {"effects": [eff("pressure", -15, 600, 2 * H), eff("heart_rate", 15, 600, 2 * H),
                                             eff("liver_toxicity", 30, 1800, H)]}},
    "ibuprofen": {"form": "pill", "min_level": 0,
                  "effects": [eff("analgesia", 18, 60, 40 * 60), eff("antipyretic", 0.6, 300, 4 * H), eff("concussion_relief", 1.0, 120, 2 * H)],
                  "dose": {"limit": 3, "window_hours": 24},
                  "overdose": {"effects": [eff("coagulation", -0.3, 0, 2 * H)]}},
    "ketorolac": {"form": "injection", "min_level": 3, "effects": [eff("analgesia", 35, 30, 20 * 60)],
                  "dose": {"limit": 2, "window_hours": 12},
                  "overdose": {"effects": [eff("coagulation", -0.4, 0, 2 * H)]}},
    "tramadol": {"form": "pill", "min_level": 4, "opioid": True,
                 "effects": [eff("analgesia", 35, 120, 40 * 60), eff("resp_depression", 0.1, 120, 40 * 60)],
                 "dose": {"limit": 2, "window_hours": 12},
                 "overdose": {"effects": [eff("resp_depression", 0.4, 0, 30 * 60), eff("sedation", 30, 0, 30 * 60)], "arrest_chance": 0.1}},
    "naloxone": {"form": "injection", "min_level": 4, "special": "opioid_antidote", "effects": []},
    # Третий этап: диабет (п. 8) — инсулин сам себе, глюкоза.
    "insulin": {"form": "injection", "min_level": 0, "effects": [eff("insulin", 3, 300, 2 * H)],
                "dose": {"limit": 3, "window_hours": 12},
                "overdose": {"effects": [eff("insulin", 4, 0, 2 * H)]}},
    "glucose_tablets": {"form": "pill", "min_level": 0, "special": "glucose", "effects": []},
    # П11: Регенератин — редкая одноразовая ручка, снимает долю следов травм с части, куда уколот.
    "regenerine": {"form": "injection", "min_level": 0, "special": "regenerine", "effects": []},
    # Третий этап: иммуносупрессор против отторжения (п. 7.1) — курс раз в 12 часов.
    "cyclosporine": {"form": "injection", "min_level": 4, "effects": [eff("immunosuppression", 1, 300, 12 * H)],
                     "dose": {"limit": 1, "window_hours": 12},
                     "overdose": {"effects": [eff("liver_toxicity", 15, 600, 2 * H)]}},
    "amoxicillin": {"form": "pill", "min_level": 4, "effects": [eff("antibiotic", 10, 600, 8 * H)],
                    "dose": {"limit": 1, "window_hours": 8},
                    "overdose": {"effects": [eff("pressure", -10, 300, H), eff("heart_rate", 10, 300, H)]}},
    "ceftriaxone": {"form": "injection", "min_level": 5, "effects": [eff("antibiotic", 13, 300, 12 * H)],
                    "dose": {"limit": 1, "window_hours": 12},
                    "overdose": {"effects": [eff("pressure", -15, 300, H), eff("heart_rate", 15, 300, H)]}},
    "diazepam": {"form": "injection", "min_level": 5, "substance": {"id": "benzo", "amount": 1.0}, "effects": [eff("sedation", 40, 60, 30 * 60), eff("heart_rate", -10, 60, 30 * 60)],
                 "dose": {"limit": 2, "window_hours": 8},
                 "overdose": {"effects": [eff("sedation", 70, 0, 40 * 60), eff("resp_depression", 0.3, 0, 40 * 60)], "arrest_chance": 0.05}},
    "norepinephrine": {"form": "drip", "min_level": 6, "effects": [eff("pressure", 30, 30, 20 * 60), eff("heart_rate", 10, 30, 20 * 60)],
                       "dose": {"limit": 2, "window_hours": 2},
                       "overdose": {"effects": [eff("pressure", 40, 0, 20 * 60), eff("heart_rate", 40, 0, 20 * 60)]}},
    # Внутривенное питание (RP Culinary, замечания 37 и 41 живого теста): добавки в пакет физраствора на стойке.
    # Состав — на 1 мл (дозу); флакон 10 мл — полный приём. Без RP Culinary ничего не дают (глюкоза — сахар диабетику).
    "iv_glucose": {"form": "drip", "min_level": 3, "effects": [], "nutrition": {"carbs": 10}},
    "iv_amino_acids": {"form": "drip", "min_level": 3, "effects": [], "nutrition": {"protein": 5}},
    "iv_lipids": {"form": "drip", "min_level": 3, "effects": [], "nutrition": {"fat": 5}},
    "iv_vitamins": {"form": "drip", "min_level": 3, "effects": [], "nutrition": {"vitamins": 6}},
    "atropine": {"form": "injection", "min_level": 5, "effects": [eff("heart_rate", 25, 30, 15 * 60)],
                 "dose": {"limit": 3, "window_hours": 1},
                 "overdose": {"effects": [eff("heart_rate", 50, 0, 30 * 60), eff("sedation", 20, 0, 30 * 60)]}},
    "antiseptic": {"form": "topical", "min_level": 0, "special": "antiseptic", "effects": []},
    "antibiotic_ointment": {"form": "topical", "min_level": 2, "special": "antibiotic_ointment", "effects": []},
    "cold_pack": {"form": "topical", "min_level": 0, "special": "cold_pack", "effects": []},
    "warming_ointment": {"form": "topical", "min_level": 0, "special": "warming_ointment", "effects": []},
    # Третий этап: анестезия (п. 3).
    "lidocaine": {"form": "injection", "min_level": 4, "effects": [eff("local_anesthesia", 1, 0, 20 * 60), eff("antiarrhythmic", 1, 0, 20 * 60)],
                  "dose": {"limit": 4, "window_hours": 2},
                  "overdose": {"effects": [eff("heart_rate", -25, 0, 20 * 60), eff("pressure", -20, 0, 20 * 60)]}},
    "ketamine": {"form": "injection", "min_level": 7, "effects": [eff("anesthesia", 1, 15, 5 * 60), eff("pressure", 10, 15, 5 * 60),
                                                                   eff("heart_rate", 15, 15, 5 * 60)],
                 "dose": {"limit": 3, "window_hours": 2},
                 "overdose": {"effects": [eff("anesthesia", 1, 0, 20 * 60), eff("resp_depression", 0.4, 0, 20 * 60)], "arrest_chance": 0.05}},
    "propofol": {"form": "injection", "min_level": 7, "effects": [eff("anesthesia", 1, 10, 10 * 60), eff("resp_depression", 0.6, 10, 10 * 60),
                                                                   eff("pressure", -10, 10, 10 * 60)],
                 "dose": {"limit": 3, "window_hours": 2},
                 "overdose": {"effects": [eff("anesthesia", 1, 0, 30 * 60), eff("resp_depression", 0.9, 0, 30 * 60),
                                          eff("pressure", -25, 0, 30 * 60)], "arrest_chance": 0.2}},
}
# Антипсихотик (RP Psyche, 26.10): на 4 часа приглушает галлюцинации и понемногу поднимает рассудок; побочка — вялость.
DRUGS["haloperidol"] = {"form": "pill", "min_level": 4,
                        "effects": [eff("antipsychotic", 1.0, 600, 4 * H), eff("sedation", 15, 600, 4 * H)],
                        "dose": {"limit": 2, "window_hours": 24},
                        "overdose": {"effects": [eff("sedation", 50, 0, 2 * H), eff("heart_rate", -15, 0, 2 * H)]}}
# Снотворное (RP Needs, 30.10): действует сразу, пока в крови; уснуть можно всегда, сон крепкий. Бензодиазепин.
DRUGS["nitrazepam"] = {"form": "pill", "min_level": 2, "substance": {"id": "benzo", "amount": 0.5},
                       "effects": [eff("hypnotic", 1.0, 0, 2 * H)],
                       "dose": {"limit": 2, "window_hours": 8},
                       "overdose": {"effects": [eff("sedation", 70, 0, 40 * 60), eff("resp_depression", 0.3, 0, 40 * 60)], "arrest_chance": 0.05}}
# ---------------- Боевые стимуляторы (docs/14_combat_stims.md, запрос 26.11) ----------------
# Одноразовые ручки без выбора дозы и мини-игры. Действие по времени с укола: effects - основное (длительность растёт
# с повторной дозой на половину), stim.after - свой откат (задержка от укола), stim.comedown - доля общего отката.
# Предел доз и окно - dose; сверх предела - overdose (arrest_chance - шанс фибрилляции). Длительности - как в Таркове,
# 15-минутные - 10 минут. Привыкание - только у Обдолбоса (substance stimulant, отдых до недели RP).
def stim(duration, effects, after=(), limit=2, window_min=30, overdose=(), arrest=0.0, comedown=1.0, heart=1.0, **extra):
    d = {"form": "injection", "min_level": 0, "seconds": 2, "effects": list(effects),
         "dose": {"limit": limit, "window_hours": window_min / 60.0},
         "overdose": {"effects": list(overdose), "arrest_chance": arrest},
         "stim": {"duration": duration, "after": list(after), "comedown": comedown, "heart_load": heart}}
    if "lottery" in extra:
        d["stim"]["lottery"] = extra.pop("lottery")
    d.update(extra)
    return d
# Общая передозировка: сердце колотится, давление, аритмия, дрожь, тошнота.
def od(seconds=120, hr=30, bp=15, arr=0.05, tremor=0.4, nausea=0):
    out = [eff("heart_rate", hr, 0, seconds), eff("pressure", bp, 0, seconds), eff("arrhythmia", arr, 0, seconds),
           eff("tremor", tremor, 0, seconds)]
    if nausea:
        out.append(eff("nausea", 1, 20, nausea))
    return out
STIMS = {
    "stim_propitol": stim(300, [eff("analgesia", 40, 0, 300), eff("healing", 0.5, 0, 300), eff("coagulation", 0.3, 0, 300),
                                eff("wound_resist", 0.15, 0, 300)],
                          after=[eff("tremor", 0.4, 270, 30), eff("tunnel_vision", 0.4, 270, 30)],
                          overdose=od(120, 25, 15, 0.05, 0.5, 60), arrest=0.05),
    "stim_st1": stim(180, [eff("stamina_cost", 0.2, 0, 180), eff("strength", 0.25, 0, 180), eff("stress_resist", 0.3, 0, 180)],
                     after=[eff("thirst", 1.5, 100, 180), eff("hunger", 6, 100, 180)], overdose=od(120, 30, 15, 0.05)),
    "stim_st6": stim(240, [eff("stamina_max", 0.3, 0, 240), eff("stamina_regen", 1.0, 0, 240)],
                     after=[eff("tremor", 0.4, 200, 40), eff("tunnel_vision", 0.4, 200, 40)], comedown=1.33,
                     overdose=od(120, 35, 15, 0.08, 0.4, 60)),
    "stim_sgustin": stim(180, [eff("coagulation", 0.6, 0, 180)],
                         after=[eff("tremor", 0.3, 170, 40), eff("thirst", 3, 170, 40)], limit=1, window_min=60,
                         overdose=od(120, 15, 25, 0.05, 0.3)),
    "stim_agf1": stim(60, [eff("coagulation", 0.4, 0, 60), eff("wound_resist", 0.1, 0, 60)],
                      after=[eff("thirst", 1.5, 60, 120)], overdose=od(60, 20, 10, 0.03, 0.3)),
    "stim_perftoran": stim(60, [eff("oxygen", 0.6, 0, 60), eff("coagulation", 0.3, 0, 60), eff("healing", 0.5, 0, 60)],
                           after=[eff("wound_resist", -0.2, 60, 60), eff("hunger", 6, 60, 60)], window_min=60,
                           overdose=od(60, 15, -20, 0.03, 0.2, 40)),
    "stim_l1": stim(120, [eff("stamina_max", 0.3, 0, 120), eff("strength", 0.2, 0, 120), eff("stamina_cost", 0.15, 0, 120),
                          eff("pressure", 15, 0, 120), eff("heart_rate", 15, 0, 120)],
                    after=[eff("thirst", 2, 0, 60), eff("hunger", 6, 0, 60)], limit=1, heart=1.5,
                    overdose=od(120, 35, 30, 0.1, 0.5), arrest=0.1),
    "stim_meldonium": stim(600, [eff("stamina_cost", 0.2, 0, 600), eff("stamina_regen", 0.25, 0, 600), eff("strength", 0.1, 0, 600)],
                           after=[eff("thirst", 0.5, 30, 600), eff("hunger", 2, 30, 600)], window_min=120, heart=0.5,
                           overdose=od(180, 20, 10, 0.03, 0.3)),
    "stim_trimafen": stim(180, [eff("stamina_cost", 0.1, 0, 180), eff("stamina_max", 0.1, 0, 180), eff("stamina_regen", 2.0, 0, 180),
                                eff("strength", 0.1, 0, 180), eff("stress_resist", 0.2, 0, 180), eff("action_speed", 0.1, 0, 180)],
                          after=[eff("thirst", 1.5, 0, 180), eff("hunger", 5, 0, 180)], overdose=od(120, 30, 15, 0.05, 0.4, 60)),
    "stim_3b": stim(240, [eff("action_speed", 0.2, 0, 240), eff("steady_aim", 0.4, 0, 240), eff("strength", 0.1, 0, 240),
                          eff("stamina_regen", 0.3, 0, 240)],
                    after=[eff("tremor", 0.4, 220, 45), eff("hunger", 5, 120, 120)], overdose=od(120, 25, 10, 0.05, 0.6)),
    "stim_2a2": stim(600, [eff("action_speed", 0.1, 0, 600), eff("steady_aim", 0.3, 0, 600), eff("burden", 0.15, 0, 600)],
                     after=[eff("thirst", 0.5, 0, 600)], window_min=120, heart=0.5, overdose=od(180, 20, 10, 0.03, 0.4)),
    "stim_mule": stim(600, [eff("burden", 0.5, 0, 600)], after=[eff("healing", -0.3, 0, 600)], window_min=120, heart=0.5,
                      overdose=od(180, 20, 15, 0.03, 0.3)),
    "stim_p22": stim(60, [eff("wound_resist", 0.3, 0, 60), eff("coagulation", 0.3, 0, 60), eff("stress_resist", 0.3, 0, 60)],
                     after=[eff("stamina_cost", -0.3, 60, 60), eff("stamina_regen", -0.3, 60, 60)], limit=1,
                     overdose=od(60, 30, 15, 0.1, 0.4)),
    "stim_p16": stim(40, [eff("strength", 0.4, 0, 40), eff("healing", 0.5, 0, 40)],
                     after=[eff("wound_resist", -0.3, 40, 180), eff("coagulation", -0.3, 40, 180), eff("tremor", 0.3, 40, 20)],
                     limit=1, overdose=od(60, 30, 15, 0.08, 0.5)),
    "stim_regenerat": stim(60, [eff("healing", 4.0, 0, 60)],
                           after=[eff("hunger", 20, 65, 20), eff("stamina_regen", -0.3, 85, 60), eff("wound_resist", -0.2, 85, 60)],
                           limit=1, window_min=60, overdose=od(60, 20, 10, 0.03, 0.3, 60)),
    "stim_st9": stim(300, [eff("cooling", 0.8, 0, 300)],
                     after=[eff("tremor", 0.2, 0, 420), eff("healing", -0.2, 0, 420), eff("analgesia", -15, 300, 120)],
                     overdose=od(120, 20, 10, 0.03, 0.4)),
    "stim_st12": stim(600, [eff("warming", 0.8, 0, 600), eff("steady_aim", 0.2, 0, 600)],
                      after=[eff("body_temp", 1.2, 600, 300)], window_min=120, overdose=od(180, 20, 10, 0.03, 0.3)),
    # Обдолбос: сначала исход по таблице, потом эффекты из своих списков; смерть не лечится. Сила хороших выше любого
    # обычного стимулятора. Привыкание держится до недели RP (stimulant 2,8 дозы - около 42 толерантности, спад 6 в RP-сутки).
    "stim_obdolbos": stim(180, [], limit=1, window_min=60, comedown=1.5, heart=1.5,
                          overdose=od(120, 40, 20, 0.2, 0.7, 60), arrest=0.2,
                          substance={"id": "stimulant", "amount": 2.8},
                          lottery={
                              "outcomes": [{"weight": 10, "death": True}, {"weight": 20, "bad": 3},
                                           {"weight": 20, "bad": 2, "good": 1}, {"weight": 20, "good": 2, "bad": 1},
                                           {"weight": 20, "good": 3}, {"weight": 10, "good": 5}],
                              "good": [[eff("analgesia", 100, 0, 180)], [eff("strength", 0.5, 0, 180)],
                                       [eff("stamina_cost", 1.0, 0, 180)], [eff("coagulation", 1.0, 0, 180)],
                                       [eff("healing", 6.0, 0, 180)], [eff("stress_resist", 1.0, 0, 180)],
                                       [eff("action_speed", 0.4, 0, 180)], [eff("steady_aim", 1.0, 0, 180)]],
                              "bad": [[eff("hallucination", 15, 0, 180)], [eff("tunnel_vision", 0.7, 0, 180)],
                                      [eff("nausea", 1, 20, 60)], [eff("tremor", 0.8, 0, 180)],
                                      [eff("stamina_max", -0.5, 0, 180)], [eff("arrhythmia", 0.15, 0, 180)]]}),
}
DRUGS.update(STIMS)
# Препарат в крови (решения, п. 1.16): мг в стандартной дозе (1 мл = 1 доза) и единица; полувыведение — где своё.
KINETICS = {
    "paracetamol": {"mg_per_dose": 500}, "ibuprofen": {"mg_per_dose": 400}, "ketorolac": {"mg_per_dose": 30},
    "tramadol": {"mg_per_dose": 50}, "naloxone": {"mg_per_dose": 0.4}, "insulin": {"mg_per_dose": 10, "unit": "iu"},
    "glucose_tablets": {"mg_per_dose": 4000}, "cyclosporine": {"mg_per_dose": 100}, "amoxicillin": {"mg_per_dose": 500},
    "ceftriaxone": {"mg_per_dose": 250}, "diazepam": {"mg_per_dose": 5}, "atropine": {"mg_per_dose": 1},
    "lidocaine": {"mg_per_dose": 20}, "ketamine": {"mg_per_dose": 50}, "haloperidol": {"mg_per_dose": 5},
    "nitrazepam": {"mg_per_dose": 5, "half_life_minutes": 30, "min_level": 0.5},
    # Капельница: короткое полувыведение — действует, пока капает.
    "norepinephrine": {"mg_per_dose": 1, "half_life_minutes": 2.5},
    "propofol": {"mg_per_dose": 10, "half_life_minutes": 4},
}
# Наркоз пропофолом держится капельницей (решения, п. 1.16).
DRUGS["propofol"]["form"] = "drip"
for name, k in KINETICS.items():
    DRUGS[name]["kinetics"] = k
for name, d in DRUGS.items():
    obj = {"items": [f"rpmedicine:{name}"]}
    obj.update(d)
    write(f"{DATA}/rpmedicine/rpmedicine/drugs/{name}.json", obj)

ALIASES = {
    # LR Tactical — наши препараты.
    "rpmedicine:lr_goldenstar": "rpmedicine:antiseptic", "rpmedicine:lr_vaseline": "rpmedicine:antibiotic_ointment",
    "rpmedicine:lr_ibuprofen": "rpmedicine:ibuprofen", "rpmedicine:lr_amoxycillin": "rpmedicine:amoxicillin",
    # Survival Instinct (остаётся в сборке)
    "survival_instinct:bandage": "rpmedicine:bandage", "survival_instinct:homemade_bandage": "rpmedicine:bandage",
    "survival_instinct:analgesic": "rpmedicine:painkillers",
    "survival_instinct:morphine_injector": "rpmedicine:morphine", "survival_instinct:morphine_syringe": "rpmedicine:morphine",
    "survival_instinct:adrenaline_injector": "rpmedicine:adrenaline", "survival_instinct:adrenaline_syringe": "rpmedicine:adrenaline",
    # Tactical Aid (инъекторы)
    "tactical_aid:adrenalineinjector": "rpmedicine:adrenaline", "tactical_aid:adrenalineinjector_ii": "rpmedicine:adrenaline",
    "tactical_aid:adrenalineinjector_iii": "rpmedicine:adrenaline",
    "tactical_aid:painlessinjector": "rpmedicine:morphine", "tactical_aid:relief_injector": "rpmedicine:painkillers",
    # Tactical Medicine (удаляется; на время перехода)
    "tacmed:bandage": "rpmedicine:pressure_dressing", "tacmed:hemostatic": "rpmedicine:hemostatic_gauze",
    "tacmed:tourniquet": "rpmedicine:tourniquet", "tacmed:esmarch_tourniquet": "rpmedicine:esmarch",
    "tacmed:splint": "rpmedicine:splint", "tacmed:chest_seal": "rpmedicine:occlusive_dressing",
    "tacmed:needle_14g": "rpmedicine:decompression_needle", "tacmed:promedol": "rpmedicine:morphine",
    "tacmed:nefopam": "rpmedicine:painkillers", "tacmed:pill_pack": "rpmedicine:painkillers",
    "tacmed:saline": "rpmedicine:saline", "tacmed:npa": "rpmedicine:airway", "tacmed:ambu_bag": "rpmedicine:ambu_bag",
    "tacmed:defibrillator": "rpmedicine:defibrillator",
}
write(f"{DATA}/rpmedicine/rpmedicine/item_aliases/default.json", {"aliases": ALIASES})

# Мобы: по умолчанию никому (у всех ванильное здоровье). Пример в docs/datapack.md.
write(f"{DATA}/rpmedicine/rpmedicine/mobs/default.json",
      {"entities": [], "bleeding": True, "fracture": True, "pain_shock": True})

# ---------------------------------------------------------------- теги
# Вещества от модов сборки (кофеин, алкоголь, никотин) с 0.9.0 — в общей базе RP Core (rpcore/consumables,
# RP Core/scripts/gen_consumables.py). Свой датапак rpmedicine/substances остаётся для сторонних наборов, по умолчанию пуст.

# Питание (состав продуктов, напитки) с 0.3.0 — в RP Culinary: RP Culinary/scripts/gen_nutrition.py.
def mc(*ids): return [f"minecraft:{i}" for i in ids]
def ns(n, *ids): return [f"{n}:{i}" for i in ids]

medical = [f"rpmedicine:{i[0]}" for i in ITEMS] + [f"rpmedicine:{d}" for d in DRUGS] + ["rpmedicine:blood_sample", "rpmedicine:blood_type_test", "rpmedicine:filled_syringe", "rpmedicine:dirty_syringe", "rpmedicine:used_pen", "rpmedicine:dirty_test_tube", "rpmedicine:test_tube", "rpmedicine:syringe", "rpmedicine:osteosynthesis_kit", "rpmedicine:surgical_mask", "rpmedicine:surgical_gloves", "rpmedicine:laryngoscope", "rpmedicine:severed_limb", "rpmedicine:organ_container", "rpmedicine:organ", "rpmedicine:chlorhexidine_hands", "rpmedicine:chlorhexidine_skin", "rpmedicine:chlorhexidine_concentrate"]
write(f"{DATA}/rpmedicine/tags/items/medical_items.json",
      {"replace": False, "values": medical + [{"id": k, "required": False} for k in sorted(ALIASES)]
                + [{"id": "lrtactical:consumable", "required": False}]})
write(f"{DATA}/rpmedicine/tags/items/finishing_weapons.json",
      {"replace": False, "values": [{"id": "tacz:modern_kinetic_gun", "required": False}]})
write(f"{DATA}/rpmedicine/tags/entity_types/biting_mobs.json",
      {"replace": False, "values": ["minecraft:wolf", "minecraft:spider", "minecraft:cave_spider", "minecraft:zombie",
                                    "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager", "minecraft:silverfish",
                                    "minecraft:endermite", "minecraft:polar_bear", "minecraft:fox", "minecraft:cat",
                                    "minecraft:ocelot", "minecraft:panda", "minecraft:hoglin", "minecraft:zoglin",
                                    "minecraft:piglin", "minecraft:axolotl"]})

# ---------------------------------------------------------------- госпиталь (второй этап): функции чужих блоков
MOA_COLORS = ["amarilla", "azul", "azulclara", "blanca", "cafe", "cian", "gris", "grisclara", "magenta", "morada",
              "naranja", "negra", "roja", "rosa", "verde", "verdelima"]
HOSPITAL = {
    # Свои блоки (забраны из Industrial Hellscape и Health & Disease, решения, п. 1.16) и кровати других модов (мягко).
    "beds": {"function": "bed", "blocks": ["rpmedicine:hospital_bed"] + [f"moa_decor_science:camah{c}" for c in MOA_COLORS]
             + ["multibeds:cot"]},
    "operating_tables": {"function": "operating_table", "blocks": ["rpmedicine:operating_table"]},
    # Операционный стол — и стол с фиксацией.
    "restraint_tables": {"function": "restraint_table", "blocks": ["rpmedicine:operating_table"]},
    "monitors": {"function": "monitor", "blocks": ["rpmedicine:vitals_monitor", "moa_decor_science:lectordesignosvitales"], "radius": 3},
    "iv_stands": {"function": "iv_stand", "blocks": ["rpmedicine:iv_stand"], "radius": 3},
    # Холодильник — пока чужой; термостат держит пробирки.
    "fridges": {"function": "fridge", "blocks": ["refurbished_furniture:light_fridge", "refurbished_furniture:dark_fridge",
                                                 "refurbished_furniture:light_freezer", "refurbished_furniture:dark_freezer",
                                                 "sa_decor:fridge", "sa_decor:fridge_green", "sa_decor:fridge_red",
                                                 "sa_decor:refrigerator", "sa_decor:freezer",
                                                 "doomsday_decoration:fridge", "doomsday_decoration:fridge_2",
                                                 "doomsday_decoration:freezer", "survival_instinct:refrigerator",
                                                 "zombie_extreme:fridge", "butchery:freezer",
                                                 "rpmedicine:thermostat"]},
    "labs": {"function": "lab", "blocks": ["moa_decor_science:microscopio", "rpmedicine:lab_table"]},
    "sterilizers": {"function": "sterilizer", "blocks": ["rpmedicine:sterilizer"]},
    "oxygen": {"function": "oxygen", "blocks": ["rpmedicine:oxygen_tank"], "radius": 3},
}
for name, obj in HOSPITAL.items():
    write(f"{DATA}/rpmedicine/rpmedicine/hospital_blocks/{name}.json", obj)

# ---------------------------------------------------------------- вылить кровь крафтом (запрос 03.12)
POUR = {"pour_blood_bag": ("rpmedicine:blood_bag", "rpmedicine:empty_blood_bag"),
        "pour_blood_sample": ("rpmedicine:blood_sample", "rpmedicine:dirty_test_tube")}
for name, (src, dst) in POUR.items():
    write(f"{DATA}/rpmedicine/recipes/{name}.json",
          {"type": "minecraft:crafting_shapeless", "ingredients": [{"item": src}], "result": {"item": dst, "count": 1}})


# ---------------------------------------------------------------- звуки (заглушки: ссылки на ванильные звуковые события)
# Ссылка на событие ("type": "event"), а не на файл: пути файлов в ресурсах ванили меняются от версии к версии.
SOUNDS = {
    "heartbeat": "minecraft:block.note_block.basedrum", "heavy_breathing": "minecraft:entity.player.hurt_drown",
    "ear_ringing": "minecraft:block.note_block.bell", "bandage": "minecraft:item.armor.equip_leather",
    "injection": "minecraft:ui.button.click", "tourniquet": "minecraft:item.armor.equip_chain",
    "defib_shock": "minecraft:block.fire.extinguish", "bone_break": "minecraft:entity.zombie.break_wooden_door",
    "pills": "minecraft:entity.generic.eat", "monitor_alarm": "minecraft:block.note_block.bit",
    "vomit": "minecraft:entity.player.burp",
}
# Звуки из BodyControl (VKM, MIT) и HBM's Nuclear Tech: копируются из docs/reference/родственные моды при генерации.
REL = os.path.join(os.path.dirname(__file__), "..", "docs", "reference", "родственные моды")
BC = os.path.join(REL, "BodyControl-1.0.0-alpha", "assets", "bodycontrol", "sounds")
EXTRA = os.path.join(REL, "_звуки")
BC_SOUNDS = {
    "heartbeat": ["heartbeat"], "heartbeat_fast": ["heartbeat_fast"],
    "heavy_breathing": ["heavy_breathing"], "gasp": ["breathe_gasp1", "breathe_gasp2", "breathe_gasp3", "breathe_gasp4"],
    "cough": ["cough1", "cough2"], "pain_groan": ["cramp_groan_1", "cramp_groan_2", "cramp_groan_3", "cramp_groan_4"],
    # old_groan_* из BodyControl убраны: в них речь («Я такой старый», 19.10.2026).
    "pain_moan": ["cramp_groan_1", "cramp_groan_2", "cramp_groan_3", "cramp_groan_4"],
    "bone_break": ["fracture1", "fracture2", "fracture3", "fracture4"],
    "vomit": ["vomit_1", "vomit_2", "vomit_3", "vomit_4", "x:hbm_vomit"],
    "pills": ["pill_swallow"], "injection": ["mark_done"],
    "bandage": ["bandage_wrap_1", "bandage_wrap_2", "bandage_wrap_3"], "splint": ["splint_wrap"],
    "monitor_alarm": ["alarm_beep"], "ear_ringing": ["ear_ring"], "eardrum_burst": ["eardrum_burst"],
    "flatline": ["heart_flatline"], "heart_stopping": ["heart_stopping"], "scanner": ["scanner_blip"],
    "ammonia": ["sniffle_1", "sniffle_2", "sniffle_3"], "wake_up": ["second_wind"],
    "surgery_cut": ["surgery_cut_1", "surgery_cut_2", "surgery_cut_3", "surgery_cut_4"],
    "surgery_stitch": ["surgery_stitch", "surgery_thread_pull"], "surgery_clamp": ["surgery_clamp"],
    "surgery_retract": ["surgery_retract_1", "surgery_retract_2", "surgery_retract_3", "surgery_retract_4"],
    "surgery_suction": ["surgery_suction_1", "surgery_suction_2", "surgery_suction_3", "surgery_suction_4"],
    "surgery_bleed": ["surgery_bleed_1", "surgery_bleed_2", "surgery_bleed_3", "surgery_bleed_4", "surgery_bleed_5"],
    "surgery_bone_set": ["surgery_bone_set", "surgery_bone_move_1", "surgery_bone_move_2"],
    "surgery_vessel_cut": ["surgery_vessel_cut_1", "surgery_vessel_cut_2", "surgery_vessel_cut_3", "surgery_vessel_cut_4"],
    "surgery_cautery": ["surgery_cautery_1", "surgery_cautery_2", "surgery_cautery_3", "surgery_cautery_4"],
    "surgery_error": ["surgery_error"], "surgery_trachea": ["surgery_trachea_1", "surgery_trachea_2"],
    "bone_saw": ["bone_saw_1", "bone_saw_2", "bone_saw_3", "bone_saw_4", "bone_saw_5"],
    "bone_drill": ["bone_drill_1", "bone_drill_2", "bone_drill_3"], "organ_move": ["organ_move_1", "organ_move_2", "organ_move_3", "organ_move_4"],
    "minigame_ok": ["mark_done"], "minigame_slip": ["item_slip"], "body_fall": ["fall"],
}
# Укол — короткая тихая отметка, а не писк (замечание автора 06.10).
# Дрель — тише (замечание живого теста 29: слишком громкая).
QUIET = {"injection": 0.35, "bone_drill": 0.4}
for k in BC_SOUNDS:
    SOUNDS.setdefault(k, "minecraft:ui.button.click")
import shutil
def bc_entries(k):
    out = []
    os.makedirs(f"{ASSETS}/sounds/bc", exist_ok=True)
    for name in BC_SOUNDS[k]:
        src = os.path.join(EXTRA, name[2:] + ".ogg") if name.startswith("x:") else os.path.join(BC, name + ".ogg")
        base = name[2:] if name.startswith("x:") else name
        dst = f"{ASSETS}/sounds/bc/{base}.ogg"
        if os.path.exists(src):
            shutil.copyfile(src, dst)
        if os.path.exists(dst):
            e = {"name": f"rpmedicine:bc/{base}"}
            if k in QUIET:
                e["volume"] = QUIET[k]
            out.append(e)
    return out
def sound_entries(k, v):
    # BodyControl → Tactical Medicine / Health & Disease → ссылка на ванильное событие.
    if k in BC_SOUNDS:
        e = bc_entries(k)
        if e:
            return e
    if k in foreign_assets.SOUNDS:
        return [{"name": f"rpmedicine:{foreign_assets.sound_file(k, i)}"} for i in range(len(foreign_assets.SOUNDS[k]))]
    return [{"name": v, "type": "event"}]
SOUND_JSON = {k: {"subtitle": f"subtitles.rpmedicine.{k}", "sounds": sound_entries(k, v)} for k, v in SOUNDS.items()}

# Женский голос (замечание 28): те же стоны и вскрики, переделанные scripts/female_voice.py (тон и тембр выше).
# Долго (секунды на файл) — делается, только если файла ещё нет; чтобы переделать, удалить sounds/bc_f.
FEMALE = ["pain_groan", "pain_moan", "gasp", "wake_up", "cough", "vomit"]
import female_voice  # noqa: E402
os.makedirs(f"{ASSETS}/sounds/bc_f", exist_ok=True)
for k in FEMALE:
    entries = []
    for e in SOUND_JSON[k]["sounds"]:
        base = e["name"].split("/")[-1]
        src, dst = f"{ASSETS}/sounds/bc/{base}.ogg", f"{ASSETS}/sounds/bc_f/{base}.ogg"
        if not os.path.exists(dst) and os.path.exists(src):
            female_voice.make(src, dst)
        if os.path.exists(dst):
            entries.append(dict(e, name=f"rpmedicine:bc_f/{base}"))
    SOUND_JSON[k + "_f"] = {"subtitle": f"subtitles.rpmedicine.{k}", "sounds": entries}

# Звуки предметов LR Tactical (п. 32): из его анимаций (ключи sound_effects) — играются в такт анимации в руке
# (client/geo/GeoSounds). Событие rpmedicine:lr.<имя файла>.
LR_ASSETS = os.path.join(REL, "lrtactical-1.20.1-0.4.3", "assets", "lrtactical")
LR_REFS = set()
for fn in sorted(os.listdir(os.path.join(LR_ASSETS, "animations", "consumable"))):
    anim = json.load(open(os.path.join(LR_ASSETS, "animations", "consumable", fn), encoding="utf-8"))
    for a in anim.get("animations", {}).values():
        for key in a.get("sound_effects", {}).values():
            for e in (key if isinstance(key, list) else [key]):
                if isinstance(e, dict) and e.get("effect", "").startswith("lrtactical:consumable/"):
                    LR_REFS.add(e["effect"].split("/")[-1])
os.makedirs(f"{ASSETS}/sounds/lr", exist_ok=True)
for name in sorted(LR_REFS):
    src = os.path.join(LR_ASSETS, "tacz_sounds", "consumable", name + ".ogg")
    if os.path.exists(src):
        shutil.copyfile(src, f"{ASSETS}/sounds/lr/{name}.ogg")
    if os.path.exists(f"{ASSETS}/sounds/lr/{name}.ogg"):
        SOUND_JSON[f"lr.{name}"] = {"sounds": [{"name": f"rpmedicine:lr/{name}"}]}
# Колёса кресла и каталки: файл кладёт scripts/cart_art.py (Let's Do API, cart_moving).
SOUND_JSON["cart_roll"] = {"subtitle": "subtitles.rpmedicine.cart_roll", "sounds": [{"name": "rpmedicine:cart_roll", "volume": 0.7}]}

# Голос боли (прострел и стон, docs/19_pain.md): свои звуки кладутся в sounds/pain/<flinch_m|flinch_f|moan_m|moan_f>/*.ogg
# (авторов — в docs/assets_credits.md). Пока папка пуста — прежние стоны BodyControl.
PAIN_VOICE = {"pain_flinch": "flinch_m", "pain_flinch_f": "flinch_f", "pain_moan": "moan_m", "pain_moan_f": "moan_f"}
for key, folder in PAIN_VOICE.items():
    d = f"{ASSETS}/sounds/pain/{folder}"
    files = sorted(f[:-4] for f in os.listdir(d) if f.endswith(".ogg")) if os.path.isdir(d) else []
    base = "pain_moan" + ("_f" if key.endswith("_f") else "")
    entries = [{"name": f"rpmedicine:pain/{folder}/{f}"} for f in files] or SOUND_JSON[base]["sounds"]
    SOUND_JSON[key] = {"subtitle": f"subtitles.rpmedicine.{key.removesuffix('_f')}", "sounds": entries}
write(f"{ASSETS}/sounds.json", SOUND_JSON)

# ---------------------------------------------------------------- модели и текстуры-заглушки
def png(path, pixels):
    """pixels: 16 строк по 16 RGBA."""
    raw = b"".join(b"\x00" + b"".join(struct.pack("BBBB", *p) for p in row) for row in pixels)
    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(data)

def icon(shape, color, accent):
    T = (0, 0, 0, 0)
    c = color + (255,)
    a = accent + (255,)
    d = tuple(max(0, x - 60) for x in color) + (255,)
    px = [[T] * 16 for _ in range(16)]
    def rect(x0, y0, x1, y1, col):
        for y in range(y0, y1):
            for x in range(x0, x1):
                px[y][x] = col
    if shape == "roll":       # бинт, повязка
        rect(3, 4, 13, 12, c); rect(3, 4, 13, 5, d); rect(3, 11, 13, 12, d); rect(6, 7, 10, 9, a)
    elif shape == "strap":    # жгут
        rect(2, 6, 14, 10, c); rect(6, 5, 10, 11, a)
    elif shape == "board":    # шина
        rect(4, 1, 7, 15, c); rect(9, 1, 12, 15, c); rect(3, 5, 13, 7, a); rect(3, 10, 13, 12, a)
    elif shape == "syringe":  # шприц, игла
        for i in range(10):
            rect(3 + i, 11 - i, 5 + i, 13 - i, c)
        rect(12, 2, 14, 4, a)
    elif shape == "pills":
        rect(4, 3, 12, 14, c); rect(4, 3, 12, 5, a); rect(6, 7, 10, 11, d)
    elif shape == "bag":      # физраствор, Амбу
        rect(4, 2, 12, 12, c); rect(7, 12, 9, 15, a); rect(5, 4, 11, 6, d)
    elif shape == "box":      # аптечка, подсумок, набор
        rect(2, 4, 14, 14, c); rect(7, 6, 9, 12, a); rect(5, 8, 11, 10, a)
    elif shape == "device":   # приборы
        rect(3, 3, 13, 13, c); rect(5, 5, 11, 9, a); rect(5, 10, 7, 12, d); rect(9, 10, 11, 12, d)
    elif shape == "patch":
        rect(3, 3, 13, 13, c); rect(5, 5, 11, 11, a)
    png_path = None
    return px

ICONS = {
    "bandage": ("roll", (235, 235, 225), (200, 60, 60)), "pressure_dressing": ("roll", (120, 140, 90), (230, 230, 220)),
    "hemostatic_gauze": ("roll", (230, 230, 210), (60, 120, 200)), "tourniquet": ("strap", (40, 40, 40), (200, 60, 40)),
    "esmarch": ("strap", (200, 120, 80), (150, 80, 50)), "splint": ("board", (180, 150, 90), (90, 90, 90)),
    "occlusive_dressing": ("patch", (220, 220, 220), (60, 60, 60)), "decompression_needle": ("syringe", (200, 200, 210), (90, 90, 230)),
    "painkillers": ("pills", (240, 240, 240), (60, 160, 60)), "morphine": ("syringe", (220, 220, 220), (180, 40, 40)),
    "inhaler": ("box", (70, 130, 200), (235, 235, 240)),
    "adrenaline": ("syringe", (230, 230, 200), (230, 160, 30)), "txa": ("syringe", (220, 230, 240), (60, 140, 200)),
    "stabilization_kit": ("box", (40, 110, 160), (240, 240, 240)),
    "saline": ("bag", (200, 225, 240), (120, 120, 140)),
    "ammonia": ("pills", (200, 230, 240), (40, 90, 160)), "airway": ("strap", (230, 170, 170), (230, 230, 230)),
    "ambu_bag": ("bag", (60, 80, 160), (230, 230, 230)), "defibrillator": ("device", (230, 200, 40), (60, 60, 60)),
    "pulse_oximeter": ("device", (60, 60, 70), (80, 220, 120)), "tonometer": ("device", (230, 230, 230), (60, 60, 60)),
    "medical_pouch": ("box", (90, 100, 60), (200, 50, 50)), "first_aid_kit": ("box", (200, 50, 50), (240, 240, 240)),
    "gm_scanner": ("device", (120, 40, 160), (240, 200, 60)),
    "empty_blood_bag": ("bag", (225, 225, 230), (150, 150, 160)), "blood_bag": ("bag", (170, 20, 30), (230, 230, 230)),
    "paracetamol": ("pills", (240, 240, 240), (60, 120, 220)), "ibuprofen": ("pills", (230, 120, 60), (240, 240, 240)),
    "ketorolac": ("syringe", (220, 220, 230), (120, 60, 160)), "tramadol": ("pills", (240, 240, 200), (160, 40, 40)),
    "naloxone": ("syringe", (220, 230, 220), (40, 160, 80)), "regenerine": ("syringe", (236, 236, 242), (60, 200, 190)), "amoxicillin": ("pills", (250, 220, 120), (200, 60, 60)),
    "ceftriaxone": ("syringe", (240, 240, 220), (220, 180, 40)), "diazepam": ("syringe", (220, 220, 240), (60, 90, 200)),
    "norepinephrine": ("bag", (240, 230, 200), (200, 90, 30)), "atropine": ("syringe", (230, 220, 230), (150, 30, 120)),
    "antiseptic": ("patch", (200, 170, 120), (140, 60, 30)), "antibiotic_ointment": ("pills", (240, 240, 240), (230, 200, 40)),
    "stethoscope": ("strap", (60, 60, 70), (200, 200, 210)), "thermometer": ("syringe", (240, 240, 240), (220, 40, 40)),
    "portable_scanner": ("device", (60, 90, 120), (120, 220, 240)), "hemoanalyzer": ("device", (230, 230, 230), (200, 40, 50)),
    "lancet": ("syringe", (210, 210, 220), (210, 210, 220)), "blood_draw_syringe": ("syringe", (230, 230, 240), (170, 30, 40)),
    "blood_sample": ("pills", (230, 230, 240), (170, 20, 30)), "test_tube": ("pills", (230, 235, 245), (200, 210, 225)),
    "syringe": ("syringe", (235, 235, 240), (200, 200, 210)),
    "surgical_tweezers": ("syringe", (200, 205, 215), (120, 125, 140)),
    "scalpel": ("syringe", (210, 215, 225), (90, 90, 100)), "hemostat": ("strap", (200, 205, 215), (120, 125, 140)),
    "retractor": ("board", (200, 205, 215), (120, 125, 140)), "surgical_drill": ("device", (200, 200, 205), (60, 60, 70)),
    "osteosynthesis_kit": ("box", (180, 185, 195), (90, 90, 100)), "vascular_suture": ("box", (230, 230, 235), (200, 40, 40)),
    "chest_drain": ("bag", (220, 225, 230), (120, 160, 200)), "surgical_mask": ("patch", (140, 190, 210), (240, 240, 240)),
    "surgical_gloves": ("patch", (150, 200, 230), (110, 160, 200)),
    "bone_saw": ("board", (200, 205, 215), (90, 90, 100)), "prosthetic_foot": ("box", (160, 130, 100), (90, 70, 50)),
    "peg_leg": ("board", (150, 110, 70), (110, 80, 50)), "prosthetic_hook": ("syringe", (190, 195, 200), (120, 125, 130)),
    "severed_limb": ("roll", (210, 160, 130), (150, 30, 30)),
    "organ_container": ("box", (90, 140, 170), (230, 240, 245)), "organ": ("box", (90, 140, 170), (160, 30, 40)),
    "cyclosporine": ("pills", (240, 240, 230), (120, 80, 160)), "haloperidol": ("pills", (235, 235, 245), (80, 80, 170)),
    "nitrazepam": ("pills", (230, 235, 250), (40, 50, 120)),
    "insulin": ("syringe", (230, 240, 250), (60, 120, 200)), "glucose_tablets": ("pills", (250, 250, 240), (240, 160, 40)),
    "glucometer": ("device", (60, 60, 70), (120, 200, 240)), "suture_kit": ("box", (230, 230, 235), (60, 60, 200)),
    "scissors": ("strap", (190, 195, 205), (60, 60, 60)), "medcard": ("patch", (235, 225, 200), (60, 110, 160)),
    "lidocaine": ("syringe", (235, 235, 240), (90, 160, 220)), "ketamine": ("syringe", (235, 235, 240), (200, 120, 40)),
    "propofol": ("syringe", (240, 240, 240), (245, 245, 245)),
    "iv_glucose": ("syringe", (245, 240, 200), (230, 200, 60)), "iv_amino_acids": ("syringe", (240, 235, 220), (90, 160, 90)),
    "iv_lipids": ("syringe", (248, 246, 236), (230, 220, 180)), "iv_vitamins": ("syringe", (245, 220, 160), (230, 120, 30)), "laryngoscope": ("strap", (170, 175, 185), (230, 200, 60)),
    "endotracheal_tube": ("strap", (230, 235, 240), (120, 180, 220)),
}
# Боевые стимуляторы: шприц-ручка с цветной полосой (запрос 26.11).
STIM_COLORS = {
    "stim_propitol": (90, 170, 80), "stim_st1": (230, 120, 40), "stim_st6": (240, 200, 40), "stim_sgustin": (150, 30, 40),
    "stim_agf1": (200, 80, 80), "stim_perftoran": (60, 110, 220), "stim_l1": (220, 60, 120), "stim_meldonium": (240, 240, 240),
    "stim_trimafen": (130, 90, 200), "stim_3b": (60, 180, 200), "stim_2a2": (90, 200, 150), "stim_mule": (120, 100, 70),
    "stim_p22": (200, 200, 90), "stim_p16": (230, 60, 40), "stim_regenerat": (60, 200, 110), "stim_st9": (120, 200, 240),
    "stim_st12": (240, 140, 60), "stim_obdolbos": (190, 40, 200),
}
for _n, _c in STIM_COLORS.items():
    ICONS[_n] = ("syringe", (225, 225, 230), _c)
# Текстуры из родственных модов (docs/reference/родственные моды): инъекторы в стиле Tarkov из Tactical Aid
# (17612), инструменты и приборы из BodyControl (VKM). Авторы — в docs/assets_credits.md.
TA = "tactical_aid-1.20.1-v1.3.9/assets/tactical_aid/textures/item/"
BCT = "BodyControl-1.0.0-alpha/assets/bodycontrol/textures/item/"
REL_TEXTURES = {
    "adrenaline": TA + "adrenaline.png", "txa": TA + "quickaction.png", "ketorolac": TA + "painless.png",
    "naloxone": TA + "metabolize.png", "diazepam": TA + "relief.png", "atropine": TA + "aggressiveness.png",
    "ceftriaxone": TA + "glucose.png", "norepinephrine": TA + "igu.png", "ketamine": TA + "narcotism.png",
    "lidocaine": TA + "adrenaline_ii.png", "propofol": BCT + "emulsion_vial.png", "syringe": BCT + "insulin_syringe.png",
    "blood_draw_syringe": BCT + "syringe.png", "surgical_tweezers": BCT + "tweezers.png", "test_tube": BCT + "microtube.png",
    "portable_scanner": BCT + "advanced_scanner.png", "hemoanalyzer": BCT + "organ_scanner.png", "lancet": BCT + "surgical_needle.png",
    "medcard": BCT + "tablet.png", "organ_container": BCT + "cooler_bag.png", "organ": BCT + "donor_heart.png",
    "cyclosporine": BCT + "immunosuppressant.png", "insulin": BCT + "insulin_syringe.png", "stabilization_kit": BCT + "medical_kit.png",
    "scalpel": BCT + "scalpel.png", "surgical_gloves": BCT + "gloves.png", "vascular_suture": BCT + "surgical_thread.png",
}
def rel_texture(name):
    src = os.path.join(REL, REL_TEXTURES[name])
    dst = f"{ASSETS}/textures/item/{name}.png"
    if not os.path.exists(src):
        return os.path.exists(dst)
    from PIL import Image
    im = Image.open(src).convert("RGBA")
    w, h = im.size
    if h > w:
        im = im.crop((0, 0, w, w))
    if w not in (16, 32, 64):
        im = im.resize((32, 32), Image.LANCZOS)
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    im.save(dst)
    return True
import item_art  # noqa: E402
for name, (shape, color, accent) in ICONS.items():
    if name in item_art.HAND_MODELS:
        continue
    # Текстуры из Tactical Medicine и Health & Disease кладёт scripts/foreign_assets.py — не затираем.
    if name in REL_TEXTURES and rel_texture(name):
        pass
    elif name not in foreign_assets.TEXTURES:
        png(f"{ASSETS}/textures/item/{name}.png", icon(shape, color, accent))
    write(f"{ASSETS}/models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"rpmedicine:item/{name}"}})

# Внешний вид предметов: иконки, 3D-модели, варианты органов и конечностей (перезаписывает заглушки выше).
item_art.main()
import iv_stand_art  # noqa: E402
iv_stand_art.main()
import hospital_art  # noqa: E402
hospital_art.main()
# Модели и иконки по замечаниям 09.10 (И1–И44) — поверх того, что сделал item_art.
import item_models  # noqa: E402
item_models.main()
# Кресло, каталка, хирургическая лампа (27.10.2026).
import cart_art  # noqa: E402
cart_art.main()

write(os.path.join(ROOT, "pack.mcmeta"), {"pack": {"description": "RP Medicine resources", "pack_format": 15}})
print("готово:", len(rules), "правил урона,", len(ITEMS), "предметов,", len(DRUGS), "препаратов,", len(ALIASES), "аналогов")

# ---------------------------------------------------------------- площадка для GameTest (7×5×7, пол из камня)
import gzip
def nbt_named(tag_type, name, payload):
    n = name.encode("utf-8")
    return bytes([tag_type]) + struct.pack(">H", len(n)) + n + payload
def nbt_int(v): return struct.pack(">i", v)
def nbt_string(s):
    b = s.encode("utf-8"); return struct.pack(">H", len(b)) + b
def nbt_list(elem_type, items): return bytes([elem_type]) + struct.pack(">i", len(items)) + b"".join(items)
def nbt_compound(entries): return b"".join(entries) + b"\x00"

SX, SY, SZ = 7, 5, 7
palette = [nbt_compound([nbt_named(8, "Name", nbt_string("minecraft:stone"))])]
blocks = []
for x in range(SX):
    for z in range(SZ):
        blocks.append(nbt_compound([nbt_named(9, "pos", nbt_list(3, [nbt_int(x), nbt_int(0), nbt_int(z)])),
                                    nbt_named(3, "state", nbt_int(0))]))
root = nbt_compound([
    nbt_named(3, "DataVersion", nbt_int(3465)),
    nbt_named(9, "size", nbt_list(3, [nbt_int(SX), nbt_int(SY), nbt_int(SZ)])),
    nbt_named(9, "palette", nbt_list(10, palette)),
    nbt_named(9, "blocks", nbt_list(10, blocks)),
    nbt_named(9, "entities", nbt_list(10, [])),
])
path = os.path.join(DATA, "rpmedicine", "structures", "platform.nbt")
os.makedirs(os.path.dirname(path), exist_ok=True)
with open(path, "wb") as f:
    f.write(gzip.compress(nbt_named(10, "", root), mtime=0))
