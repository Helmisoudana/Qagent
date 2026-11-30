#!/usr/bin/env python3
# Auteur : helmi soudana / QAgent
"""
Evalue les tests generes par un lancement de QAgent sur le projet demo banque-app.

Mesures :
  - tests qui compilent (les fichiers qui ne compilent pas sont retires un par un) ;
  - tests qui passent sur la version buggee ;
  - bugs detectes, methode de type Defects4J : le bug Bi est detecte si au moins un test
    echoue sur la version buggee ET passe sur la version ou seul Bi est corrige.

Usage :
  python scripts/evaluer.py qagent-output/banque-demo/20261129-203000
  python scripts/evaluer.py <dossier-du-lancement> --demo demo/banque-app --patches demo/oracle-tests/corrections

Resultats : <dossier-du-lancement>/evaluation/evaluation.json et evaluation.md
Prerequis : Java 17, Maven (mvn) et git dans le PATH.
"""
import argparse
import json
import re
import shutil
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MVN = shutil.which("mvn") or shutil.which("mvn.cmd") or "mvn"
GIT = shutil.which("git") or "git"
COMPILE_ERROR = re.compile(r"\[ERROR\]\s+/?(.+?\.java):\[(\d+),\d+\]\s*(.*)")


def run(cmd, cwd, timeout=900):
    proc = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True, encoding="utf-8",
                          errors="replace", timeout=timeout)
    return proc.returncode, proc.stdout + proc.stderr


def log(msg):
    print(f"[evaluer] {msg}", flush=True)


# Tests livres par QAgent : valides (unit, integration) et revelant un bug (suspected-bugs).
# Les tests rejetes (rejected/) ne sont pas evalues.
DELIVERED = ("unit", "integration", "suspected-bugs/unit", "suspected-bugs/integration")
# Version complete des tests dont des methodes en echec ont ete retirees (option --with-review).
REVIEW = ("to-review/unit", "to-review/integration")


def copy_generated_tests(run_dir: Path, project: Path, with_review: bool = False):
    copied = []
    for folder in DELIVERED + (REVIEW if with_review else ()):
        src_root = run_dir / folder / "src" / "test" / "java"
        if not src_root.is_dir():
            continue
        for f in src_root.rglob("*.java"):
            rel = f.relative_to(src_root)
            dest = project / "src" / "test" / "java" / rel
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(f, dest)
            copied.append(rel.as_posix())
    return copied


def compile_tests(project: Path):
    """Compile ; retire les fichiers de test qui ne compilent pas jusqu'a ce que le reste compile."""
    test_root = (project / "src" / "test" / "java").resolve()
    removed = {}
    while True:
        code, out = run([MVN, "-B", "-q", "test-compile"], project)
        if code == 0:
            return removed
        broken = {}
        for path, line, message in COMPILE_ERROR.findall(out):
            p = Path(path.replace("/C:", "C:") if re.match(r"^/[A-Za-z]:", path) else path)
            try:
                rel = p.resolve().relative_to(test_root).as_posix()
            except ValueError:
                continue
            broken.setdefault(rel, f"ligne {line}: {message.strip()}")
        if not broken:
            raise RuntimeError("La compilation echoue hors des tests generes :\n" + out[-3000:])
        for rel, first_error in broken.items():
            (test_root / rel).unlink(missing_ok=True)
            removed[rel] = first_error
            log(f"ne compile pas, retire : {rel} ({first_error[:100]})")


def run_tests(project: Path):
    """Lance tous les tests (*Test et *IT) et retourne {classe#methode: statut}."""
    reports = project / "target" / "surefire-reports"
    shutil.rmtree(reports, ignore_errors=True)
    run([MVN, "-B", "-q", "test", "-Dtest=*Test,*IT", "-Dsurefire.failIfNoSpecifiedTests=false",
         "-Dmaven.test.failure.ignore=true"], project)
    results = {}
    for xml in reports.glob("TEST-*.xml"):
        for case in ET.parse(xml).getroot().iter("testcase"):
            name = f"{case.get('classname')}#{case.get('name')}"
            if case.find("skipped") is not None:
                status = "skipped"
            elif case.find("failure") is not None or case.find("error") is not None:
                status = "failed"
            else:
                status = "passed"
            results[name] = status
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("run_dir", type=Path, help="dossier d'un lancement QAgent (contient unit/, integration/, report/)")
    parser.add_argument("--demo", type=Path, default=ROOT / "demo" / "banque-app")
    parser.add_argument("--patches", type=Path, default=ROOT / "demo" / "oracle-tests" / "corrections")
    parser.add_argument("--keep", action="store_true", help="garder le dossier de travail temporaire")
    parser.add_argument("--with-review", action="store_true",
                        help="evaluer aussi la version complete des tests de to-review/ (methodes retirees comprises)")
    args = parser.parse_args()

    run_dir = args.run_dir.resolve()
    args.demo, args.patches = args.demo.resolve(), args.patches.resolve()
    if not run_dir.is_dir():
        sys.exit(f"Dossier introuvable : {run_dir}")
    started = time.time()
    work = Path(tempfile.mkdtemp(prefix="qagent-eval-"))
    project = work / "banque-app"
    shutil.copytree(args.demo, project, ignore=shutil.ignore_patterns("target"))

    try:
        generated = copy_generated_tests(run_dir, project, args.with_review)
        log(f"{len(generated)} fichiers de test generes copies")
        if not generated:
            sys.exit("Aucun test genere dans ce lancement.")

        not_compiling = compile_tests(project)
        compiling = [g for g in generated if g not in not_compiling]
        log(f"{len(compiling)}/{len(generated)} fichiers compilent")

        buggy = run_tests(project) if compiling else {}
        failing_on_buggy = {t for t, s in buggy.items() if s == "failed"}
        log(f"version buggee : {len(buggy)} tests, {len(failing_on_buggy)} en echec")

        bugs = {}
        for patch in sorted(args.patches.glob("B*.diff")):
            bug = patch.stem
            code, out = run([GIT, "apply", str(patch)], project)
            if code != 0:
                raise RuntimeError(f"Impossible d'appliquer {patch.name} : {out}")
            try:
                fixed = run_tests(project) if failing_on_buggy else {}
            finally:
                run([GIT, "apply", "-R", str(patch)], project)
            detecting = sorted(t for t in failing_on_buggy if fixed.get(t) == "passed")
            bugs[bug] = detecting
            log(f"{bug} : {'DETECTE par ' + ', '.join(detecting) if detecting else 'non detecte'}")

        passed = sum(1 for s in buggy.values() if s == "passed")
        summary = {
            "run": str(run_dir),
            "fichiers_generes": len(generated),
            "fichiers_qui_compilent": len(compiling),
            "taux_compilation": round(len(compiling) / len(generated), 3),
            "methodes_de_test": len(buggy),
            "methodes_qui_passent_sur_version_buggee": passed,
            "methodes_en_echec_sur_version_buggee": len(failing_on_buggy),
            "bugs_detectes": sum(1 for d in bugs.values() if d),
            "bugs_total": len(bugs),
            "duree_secondes": round(time.time() - started),
        }
        result = {"resume": summary, "bugs": bugs, "ne_compilent_pas": not_compiling,
                  "resultats_version_buggee": buggy}

        out_dir = run_dir / ("evaluation-with-review" if args.with_review else "evaluation")
        out_dir.mkdir(exist_ok=True)
        (out_dir / "evaluation.json").write_text(json.dumps(result, indent=2, ensure_ascii=False), encoding="utf-8")
        (out_dir / "evaluation.md").write_text(markdown(result), encoding="utf-8")
        log(f"resultats ecrits dans {out_dir}")
        print(json.dumps(summary, indent=2, ensure_ascii=False))
    finally:
        if args.keep:
            log(f"dossier de travail conserve : {work}")
        else:
            shutil.rmtree(work, ignore_errors=True)


def markdown(r):
    s = r["resume"]
    lines = [
        "<!-- Auteur : helmi soudana / QAgent -->",
        "# Evaluation QAgent sur banque-app", "",
        f"Lancement evalue : `{s['run']}`", "",
        "| Mesure | Valeur |", "|---|---|",
        f"| Fichiers de test generes | {s['fichiers_generes']} |",
        f"| Fichiers qui compilent | {s['fichiers_qui_compilent']} ({s['taux_compilation']:.0%}) |",
        f"| Methodes de test executees | {s['methodes_de_test']} |",
        f"| Passent sur la version buggee | {s['methodes_qui_passent_sur_version_buggee']} |",
        f"| Echouent sur la version buggee | {s['methodes_en_echec_sur_version_buggee']} |",
        f"| **Bugs detectes** | **{s['bugs_detectes']} / {s['bugs_total']}** |", "",
        "## Bugs", "", "| Bug | Detecte | Tests qui le detectent |", "|---|---|---|",
    ]
    for bug, tests in r["bugs"].items():
        lines.append(f"| {bug} | {'oui' if tests else 'non'} | {'<br>'.join(tests) if tests else '-'} |")
    if r["ne_compilent_pas"]:
        lines += ["", "## Fichiers qui ne compilent pas", "", "| Fichier | Premiere erreur |", "|---|---|"]
        for f, err in r["ne_compilent_pas"].items():
            lines.append(f"| {f} | {err.replace('|', '/')} |")
    failing = [t for t, st in r["resultats_version_buggee"].items() if st == "failed"]
    if failing:
        lines += ["", "## Tests en echec sur la version buggee", "",
                  "Un echec qui ne correspond a aucun bug est un test faux (faux positif).", ""]
        lines += [f"- {t}" for t in sorted(failing)]
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    main()
