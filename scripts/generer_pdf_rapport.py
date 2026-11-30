# Auteur : helmi soudana / QAgent
# Genere docs/QAgent-rapport.pdf : synthese complete du projet, organisee selon le plan du rapport.
# Usage : python scripts/generer_pdf_rapport.py   (polices Arial et Consolas de Windows, reportlab)
from pathlib import Path
import math

from reportlab.lib import colors
from reportlab.lib.fonts import addMapping
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import cm
from reportlab.graphics.shapes import Drawing, Line, Polygon, Rect, String
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (KeepTogether, PageBreak, Paragraph, SimpleDocTemplate, Spacer, Table,
                                TableStyle)

pdfmetrics.registerFont(TTFont("Arial", "C:/Windows/Fonts/arial.ttf"))
pdfmetrics.registerFont(TTFont("Arial-Bold", "C:/Windows/Fonts/arialbd.ttf"))
pdfmetrics.registerFont(TTFont("Arial-Italic", "C:/Windows/Fonts/ariali.ttf"))
pdfmetrics.registerFont(TTFont("Consolas", "C:/Windows/Fonts/consola.ttf"))
addMapping("Arial", 0, 0, "Arial")
addMapping("Arial", 1, 0, "Arial-Bold")
addMapping("Arial", 0, 1, "Arial-Italic")

OUT = str(Path(__file__).resolve().parent.parent / "docs" / "QAgent-rapport.pdf")

INK = colors.HexColor("#1f2933")
MUTED = colors.HexColor("#5b6670")
ACCENT = colors.HexColor("#2f5d8a")
LIGHT = colors.HexColor("#e8eef5")
GOOD = colors.HexColor("#dcefe0")
BAD = colors.HexColor("#f6dcdc")
MID = colors.HexColor("#fbf0d0")
AI, AI_LINE = colors.HexColor("#fbe9d0"), colors.HexColor("#c9822b")
NOAI, NOAI_LINE = colors.HexColor("#dcefe0"), colors.HexColor("#3c8a52")
TOOL, TOOL_LINE = colors.HexColor("#e6e3f3"), colors.HexColor("#6a5fa8")

ss = getSampleStyleSheet()
base = ParagraphStyle("b", parent=ss["Normal"], fontName="Arial", fontSize=10, leading=14.5, textColor=INK,
                      spaceAfter=4)
small = ParagraphStyle("s", parent=base, fontSize=8.5, leading=11.5, textColor=MUTED)
cell = ParagraphStyle("c", parent=base, fontSize=8.5, leading=11, spaceAfter=0)
cellb = ParagraphStyle("cb", parent=cell, fontName="Arial-Bold")
h1 = ParagraphStyle("h1", parent=base, fontName="Arial-Bold", fontSize=17, leading=21, textColor=ACCENT,
                    spaceBefore=4, spaceAfter=10)
h2 = ParagraphStyle("h2", parent=base, fontName="Arial-Bold", fontSize=12, leading=16, spaceBefore=10, spaceAfter=4)
bullet = ParagraphStyle("bl", parent=base, leftIndent=12, bulletIndent=2, spaceAfter=2)
note = ParagraphStyle("n", parent=base, fontSize=9, leading=12.5, backColor=LIGHT, borderPadding=7,
                      leftIndent=7, rightIndent=7, spaceBefore=6, spaceAfter=10)
code = ParagraphStyle("code", parent=base, fontName="Consolas", fontSize=8.5, leading=11.5, backColor=LIGHT,
                      borderPadding=6, leftIndent=6, rightIndent=6, spaceBefore=4, spaceAfter=8)


def P(text, style=base):
    return Paragraph(text, style)


def B(items):
    return [Paragraph(i, bullet, bulletText="•") for i in items]


def C(text):
    return "<font name='Consolas'>" + text + "</font>"


def table(rows, widths, header=True, shades=None):
    data = [[P(c, cellb if (header and r == 0) else cell) for c in row] for r, row in enumerate(rows)]
    t = Table(data, colWidths=widths, repeatRows=1 if header else 0)
    st = [("GRID", (0, 0), (-1, -1), 0.4, colors.HexColor("#c5ccd3")),
          ("VALIGN", (0, 0), (-1, -1), "TOP"),
          ("TOPPADDING", (0, 0), (-1, -1), 3), ("BOTTOMPADDING", (0, 0), (-1, -1), 3)]
    if header:
        st.append(("BACKGROUND", (0, 0), (-1, 0), LIGHT))
    for (r, c, color) in shades or []:
        st.append(("BACKGROUND", (c, r), (c, r), color))
    t.setStyle(TableStyle(st))
    return t


# ---------------------------------------------------------------- schemas
def box(d, x, y, w, h, title, sub, fill, line):
    d.add(Rect(x, y, w, h, rx=5, ry=5, fillColor=fill, strokeColor=line, strokeWidth=1))
    d.add(String(x + w / 2, y + h - 13, title, fontName="Arial-Bold", fontSize=8.5, textAnchor="middle",
                 fillColor=INK))
    for i, s in enumerate(sub):
        d.add(String(x + w / 2, y + h - 25 - i * 10, s, fontName="Arial", fontSize=7, textAnchor="middle",
                     fillColor=MUTED))


def arrow(d, x1, y1, x2, y2, label=None):
    d.add(Line(x1, y1, x2, y2, strokeColor=MUTED, strokeWidth=1))
    a = math.atan2(y2 - y1, x2 - x1)
    L = 5
    d.add(Polygon([x2, y2, x2 - L * math.cos(a - 0.4), y2 - L * math.sin(a - 0.4),
                   x2 - L * math.cos(a + 0.4), y2 - L * math.sin(a + 0.4)], fillColor=MUTED, strokeColor=MUTED))
    if label:
        d.add(String((x1 + x2) / 2 + 3, (y1 + y2) / 2 + 3, label, fontName="Arial-Italic", fontSize=6.5,
                     fillColor=MUTED))


def legend(d, y):
    for i, (f, l, t) in enumerate([(AI, AI_LINE, "agent IA (LLM)"), (NOAI, NOAI_LINE, "controle sans IA"),
                                   (TOOL, TOOL_LINE, "outil (git, Maven, JaCoCo, PIT)")]):
        x = 10 + i * 150
        d.add(Rect(x, y, 12, 9, fillColor=f, strokeColor=l))
        d.add(String(x + 17, y + 1, t, fontName="Arial", fontSize=7.5, fillColor=INK))


def pipeline_drawing():
    W, H = 480, 245
    d = Drawing(W, H)
    bw, bh = 140, 46
    xs = [10, 170, 330]
    r1 = H - 50
    box(d, xs[0], r1, bw, bh, "1. Historique git", ["JGit : classes ajoutees", "ou modifiees"], TOOL, TOOL_LINE)
    box(d, xs[1], r1, bw, bh, "2. Lecture du code", ["au commit demande,", "JavaParser + Javadoc"], TOOL, TOOL_LINE)
    box(d, xs[2], r1, bw, bh, "3. Contexte", ["pom, signatures,", "tests existants"], NOAI, NOAI_LINE)
    arrow(d, xs[0] + bw, r1 + bh / 2, xs[1], r1 + bh / 2)
    arrow(d, xs[1] + bw, r1 + bh / 2, xs[2], r1 + bh / 2)
    r2 = r1 - 80
    box(d, xs[2], r2, bw, bh, "4. Generation", ["SINGLE : GENERALIST", "MULTI : 3 agents"], AI, AI_LINE)
    box(d, xs[1], r2, bw, bh, "5. Executer -> corriger", ["Maven + JUGE + FIXER", "+ reparations sans IA"], AI, AI_LINE)
    box(d, xs[0], r2, bw, bh, "6. Couverture", ["JaCoCo : lignes", "et branches"], TOOL, TOOL_LINE)
    arrow(d, xs[2] + bw / 2, r1, xs[2] + bw / 2, r2 + bh)
    arrow(d, xs[2], r2 + bh / 2, xs[1] + bw, r2 + bh / 2)
    arrow(d, xs[1], r2 + bh / 2, xs[0] + bw, r2 + bh / 2)
    r3 = r2 - 80
    box(d, xs[0], r3, bw, bh, "7. Mutation", ["PIT + tour sur les", "mutants survivants"], TOOL, TOOL_LINE)
    box(d, xs[1], r3, bw, bh, "8. Localisation", ["LOCALISATEUR + citation", "+ confirmation executee"], AI, AI_LINE)
    box(d, xs[2], r3, bw, bh, "9. Rapport", ["tests + JSON + Markdown,", "dossiers par statut"], NOAI, NOAI_LINE)
    arrow(d, xs[0] + bw / 2, r2, xs[0] + bw / 2, r3 + bh)
    arrow(d, xs[0] + bw, r3 + bh / 2, xs[1], r3 + bh / 2)
    arrow(d, xs[1] + bw, r3 + bh / 2, xs[2], r3 + bh / 2)
    legend(d, 8)
    return d


def loop_drawing():
    W, H = 480, 250
    d = Drawing(W, H)
    bw, bh = 128, 44
    top = H - 55
    box(d, 10, top, bw, bh, "Test genere", ["par l'ecrivain"], AI, AI_LINE)
    box(d, 176, top, bw, bh, "Reparations sans IA", ["imports, constantes,", "@Mock interdits..."], NOAI, NOAI_LINE)
    box(d, 342, top, bw, bh, "Compiler + executer", ["mvn test -Dtest=...", "copie isolee"], TOOL, TOOL_LINE)
    arrow(d, 10 + bw, top + bh / 2, 176, top + bh / 2)
    arrow(d, 176 + bw, top + bh / 2, 342, top + bh / 2)
    mid = top - 90
    box(d, 342, mid, bw, bh, "JUGE (par methode)", ["specification seule", "CODE ou TEST + citation"], AI, AI_LINE)
    box(d, 176, mid, bw, bh, "Preuves sans IA", ["citation exacte ?", "exemple de la spec ?"], NOAI, NOAI_LINE)
    box(d, 10, mid, bw, bh, "FIXER", ["erreurs reelles +", "verdicts -> correction"], AI, AI_LINE)
    arrow(d, 342 + bw / 2, top, 342 + bw / 2, mid + bh, "echec")
    arrow(d, 342, mid + bh / 2, 176 + bw, mid + bh / 2)
    arrow(d, 176, mid + bh / 2, 10 + bw, mid + bh / 2)
    d.add(String(150, mid + bh / 2 - 10, "TEST", fontName="Arial-Italic", fontSize=6.5, fillColor=MUTED))
    arrow(d, 10 + bw / 2, mid + bh, 176 + 20, top, "nouvelle version")
    bot = mid - 75
    box(d, 342, bot, bw, 34, "PASSED", [], NOAI, NOAI_LINE)
    box(d, 176, bot, bw, 34, "SUSPECTED_BUG", [], AI, AI_LINE)
    box(d, 10, bot, bw, 34, "elagage -> FAILED / ...", [], TOOL, TOOL_LINE)
    d.add(Line(342 + bw, top + bh / 2, 342 + bw + 6, top + bh / 2, strokeColor=MUTED))
    d.add(Line(342 + bw + 6, top + bh / 2, 342 + bw + 6, bot + 17, strokeColor=MUTED))
    arrow(d, 342 + bw + 6, bot + 17, 342 + bw, bot + 17)
    d.add(String(342 + bw - 14, top - 12, "passe", fontName="Arial-Italic", fontSize=6.5, fillColor=MUTED))
    arrow(d, 176 + bw / 2, mid, 176 + bw / 2, bot + 34, "tous CODE")
    arrow(d, 10 + bw / 2, mid, 10 + bw / 2, bot + 34, "3 essais epuises")
    return d


def bars_drawing():
    """Comparaison essai 19 (local) et essai 21 (Groq) : fichiers qui compilent et bugs trouves."""
    W, H = 480, 170
    d = Drawing(W, H)
    groups = [("Fichiers qui compilent (/12)", 4, 11, 12), ("Bugs detectes par les tests (/9)", 1, 3, 9),
              ("Bugs trouves ou localises (/9)", 1, 5, 9)]
    x0, base_y, maxh = 20, 30, 110
    for i, (label, a, b, total) in enumerate(groups):
        gx = x0 + i * 155
        for j, (v, col, name) in enumerate([(a, colors.HexColor("#9aa5b1"), "local 3b"),
                                            (b, ACCENT, "Groq 120b")]):
            h = maxh * v / total
            bx = gx + 25 + j * 50
            d.add(Rect(bx, base_y, 38, h, fillColor=col, strokeColor=col))
            d.add(String(bx + 19, base_y + h + 4, str(v), fontName="Arial-Bold", fontSize=9, textAnchor="middle",
                         fillColor=INK))
            d.add(String(bx + 19, base_y - 11, name, fontName="Arial", fontSize=6.5, textAnchor="middle",
                         fillColor=MUTED))
        d.add(String(gx + 69, 6, label, fontName="Arial-Bold", fontSize=7.5, textAnchor="middle", fillColor=INK))
    return d


# ---------------------------------------------------------------- contenu
story = []

# Page de titre
story += [Spacer(1, 2.6 * cm),
          P("QAgent", ParagraphStyle("t", parent=h1, fontSize=34, leading=40)),
          P("Un agent de test autonome a base de LLM", ParagraphStyle("st", parent=h1, fontSize=18, textColor=INK)),
          P("Synthese complete du projet, organisee selon le plan du rapport", base),
          Spacer(1, 16),
          table([["Matiere", "Test et Validation"],
                 ["Sujet", "Generer des tests avec un LLM, les executer, les corriger, les ameliorer par l'analyse "
                           "de mutation et distinguer un test faux d'un vrai bug du code"],
                 ["Technologies", "Java 17, Spring Boot 3, architecture hexagonale, JGit, JavaParser, JUnit 5, "
                                  "Mockito, Maven, JaCoCo, PIT ; LLM : Ollama (local) et Groq (gpt-oss-120b)"],
                 ["Projet cible", "banque-app : application Spring Boot avec 9 bugs injectes et des tests de reference"],
                 ["Resultat final", "11 fichiers de test sur 12 compilent, 97 methodes de test ; 5 bugs sur 9 trouves "
                                    "ou localises ; aucun faux bug parmi les tests signales (1 cas hors liste a verifier)"]],
                [3.6 * cm, 12.4 * cm], header=False),
          Spacer(1, 20),
          P("<b>Question centrale :</b> un agent LLM peut-il produire des tests qui <i>trouvent de vrais bugs</i>, "
            "et pas seulement des tests qui passent ?"),
          Spacer(1, 30),
          P("Ce document resume tout le travail realise (conception, realisation, 21 essais chiffres). Chaque chapitre "
            "correspond a un chapitre du rapport : il donne le contenu, les chiffres et les schemas a reprendre. "
            "Les encadres gris indiquent ce qu'il reste a ajouter dans le rapport (references, captures...).", small),
          PageBreak()]

# Sommaire
story += [P("Sommaire", h1),
          table([["Chapitre", "Contenu"],
                 ["1. Resume", "Le projet en une page, chiffres cles"],
                 ["2. Introduction", "Contexte, probleme, objectifs"],
                 ["3. Etat de l'art", "Notions du cours, outils existants, limites des LLM"],
                 ["4. Conception", "Architecture, pipeline, agents, boucle de correction, oracle, mutation"],
                 ["5. Realisation", "Technologies, configuration, projet de demonstration, tests de QAgent"],
                 ["6. Evaluation", "Protocole, progression des essais, resultat final bug par bug"],
                 ["7. Problemes rencontres", "Defauts decouverts et corriges grace aux essais"],
                 ["8. Limites et perspectives", "Ce qui manque, pistes d'amelioration"],
                 ["9. Conclusion", "Reponse a la question centrale"],
                 ["Annexes", "Utilisation, sortie produite, correspondance avec le cours, plan de soutenance"]],
                [4.5 * cm, 11.5 * cm]),
          PageBreak()]

# 1. Resume
story += [P("1. Resume", h1),
          P("Ecrire des tests coute cher, et les generateurs de tests a base de LLM produisent souvent des tests qui "
            "<b>ne compilent pas</b>, ou qui <b>passent en figeant le comportement actuel</b>, bugs compris. QAgent est "
            "un agent de test autonome qui ne livre un test qu'apres l'avoir <b>compile et execute</b>, le fait "
            "<b>corriger</b> a partir des vraies erreurs, mesure sa qualite par la <b>couverture</b> (JaCoCo) et "
            "l'<b>analyse de mutation</b> (PIT), et decide, en cas d'echec, si c'est le test ou le code qui a tort "
            "(<b>probleme de l'oracle</b>) en ne s'appuyant que sur la specification (Javadoc)."),
          P("Le systeme repose sur plusieurs agents LLM specialises (ecrivain, FIXER, JUGE, LOCALISATEUR) encadres par "
            "des <b>controles sans IA</b> : citation exacte de la specification, exemples de la specification, "
            "confirmation d'une correction par l'execution. Il a ete evalue en 21 essais sur un projet bancaire "
            "contenant 9 bugs connus."),
          P("Chiffres cles", h2),
          table([["Mesure", "Debut (essai 0)", "Fin (essai 21)"],
                 ["Fichiers de test qui compilent", "0 / 2", "<b>11 / 12</b>"],
                 ["Methodes de test livrees", "0", "<b>97</b>"],
                 ["Bugs detectes par les tests (sur 9)", "0", "<b>3</b> (B2, B4, B5)"],
                 ["Bugs trouves ou localises (sur 9)", "0", "<b>5</b> (+ B1, B6 localises a la ligne pres)"],
                 ["Faux bugs parmi les tests signales", "15 / 19 (essais 9-11)", "<b>0</b> (1 cas hors liste a verifier)"],
                 ["Score de mutation (classes simples)", "-", "45 % -> <b>81 %</b> apres le tour sur les mutants"],
                 ["Couverture des lignes (classes simples)", "-", "73 a 100 %"]],
                [7 * cm, 4 * cm, 5 * cm],
                shades=[(1, 2, GOOD), (2, 2, GOOD), (3, 2, GOOD), (4, 2, GOOD), (5, 2, GOOD), (6, 2, GOOD)]),
          Spacer(1, 8),
          P("<b>Reponse courte :</b> oui, a condition de ne pas faire confiance au LLM seul. Les tests trouvent de vrais "
            "bugs quand le LLM est encadre par l'execution reelle et par des controles mecaniques ; la taille du modele "
            "compte surtout pour la compilation des tests sur les classes complexes."),
          PageBreak()]

# 2. Introduction
story += [P("2. Introduction", h1),
          P("Contexte", h2),
          P("Les tests unitaires et d'integration sont indispensables a la qualite d'un logiciel, mais leur ecriture est "
            "longue et souvent negligee. Les grands modeles de langage (LLM) savent ecrire du code de test, ce qui laisse "
            "esperer une generation automatique. En pratique, un test genere par un LLM pose trois problemes :"),
          *B(["<b>il ne compile pas</b> : methodes ou constructeurs inventes, imports manquants, mauvais usage de "
              "Mockito (essai 0 : 0 fichier sur 2 compile) ;",
              "<b>il passe sans rien prouver</b> : le LLM lit le code et ecrit l'assertion qui correspond a ce que le code "
              "fait, y compris quand le code est faux ;",
              "<b>il accuse le code a tort</b> : quand un test echoue, un LLM conclut facilement a un bug alors que c'est "
              "le test qui est faux (essais 9 a 11 : 15 faux bugs sur 19 signales)."]),
          P("Probleme", h2),
          P("Le troisieme point est le <b>probleme de l'oracle</b> vu en cours : savoir quel est le resultat attendu "
            "d'un test. Un test genere n'a de valeur que si son oracle vient de la <b>specification</b> et non du code."),
          P("Objectifs", h2),
          *B(["generer des tests unitaires et d'integration pour les classes modifiees d'un projet Java (git) ;",
              "ne livrer que des tests qui compilent et passent, en les corrigeant automatiquement ;",
              "mesurer leur qualite : couverture (boite blanche) et score de mutation ;",
              "detecter les bugs : distinguer un test faux d'un code faux d'apres la specification seule ;",
              "localiser la ligne fautive et proposer une correction ;",
              "evaluer le tout de facon chiffree sur un projet aux bugs connus."]),
          PageBreak()]

# 3. Etat de l'art
story += [P("3. Etat de l'art", h1),
          P("Notions du cours mobilisees", h2),
          table([["Notion", "Definition", "Dans QAgent"],
                 ["Test boite noire", "Tester d'apres la specification : classes d'equivalence, valeurs limites",
                  "La Javadoc est la specification ; le JUGE ne voit jamais le code"],
                 ["Test boite blanche", "Tester d'apres la structure du code : couverture d'instructions et de branches",
                  "JaCoCo mesure les lignes et branches couvertes"],
                 ["Analyse de mutation", "Injecter de petits bugs (mutants) ; un bon jeu de tests les detecte (les tue)",
                  "PIT ; les mutants survivants sont renvoyes au LLM puis servent a localiser les bugs"],
                 ["Probleme de l'oracle", "Savoir quel resultat attendre d'un test",
                  "JUGE sur la specification seule + preuves verifiees sans IA"],
                 ["Tests unitaires / integration", "Une classe isolee (mocks) / plusieurs composants reels",
                  "JUnit 5 + Mockito ; @WebMvcTest, @DataJpaTest, @SpringBootTest selon le type de classe"],
                 ["Non-regression", "Re-tester ce qui a change", "Seules les classes modifiees dans git sont traitees"]],
                [3.4 * cm, 6.1 * cm, 6.5 * cm]),
          P("Outils de generation de tests existants", h2),
          *B(["<b>EvoSuite</b> : generation de tests Java par recherche (algorithme genetique) guidee par la couverture ; "
              "les assertions decrivent le comportement observe, donc elles figent les bugs eventuels.",
              "<b>Randoop</b> : generation aleatoire dirigee par le retour d'execution ; tests de non-regression.",
              "<b>Generateurs a base de LLM</b> (ex. ChatUniTest, TestPilot, CodaMosa, TestGen-LLM de Meta) : le LLM ecrit "
              "le test ; la plupart filtrent ou reparent les tests qui ne compilent pas ou ne passent pas, et mesurent "
              "la couverture. Le probleme de l'oracle y reste largement ouvert."]),
          P("A completer dans le rapport : references exactes (auteurs, annee, conference) pour EvoSuite, Randoop et les "
            "generateurs LLM cites ; verifier chaque reference avant de la citer.", note),
          P("Positionnement de QAgent", h2),
          P("QAgent reprend la boucle generer -> executer -> reparer des outils recents, et ajoute trois elements "
            "centres sur la <b>detection de bugs</b> : un oracle fonde sur la specification seule (le JUGE ne voit pas le "
            "code), des controles sans IA qui verifient chaque accusation, et l'utilisation des mutants survivants pour "
            "<b>localiser</b> le bug, confirmee en reexecutant les tests."),
          PageBreak()]

# 4. Conception
story += [P("4. Conception", h1),
          P("4.1 Pipeline general", h2),
          P("Une requete REST donne le chemin d'un depot git Maven. Pour chaque classe modifiee, QAgent enchaine les "
            "etapes ci-dessous. Le depot cible n'est jamais modifie : tout est execute dans une copie isolee extraite du "
            "commit analyse."),
          pipeline_drawing(),
          P("4.2 Architecture hexagonale", h2),
          P(C("domain/") + "  modeles et regles metier, sans framework<br/>" +
            C("application/") + "  pipeline, boucles, prompts (Java pur) ; ports : GitHistory, SourceCodeReader, "
            "LlmAgent, TestRunner, QualityAnalyzer, TestCodeEditor, TestRepair, TestOutput<br/>" +
            C("infrastructure/") + "  adaptateurs : REST, JGit, Ollama, API compatible OpenAI (Groq), Maven "
            "(Surefire, JaCoCo, PIT), JavaParser, fichiers", code),
          P("Regle de dependance : infrastructure -> application -> domain. Interet concret : passer d'Ollama a Groq "
            "n'a demande qu'un nouvel adaptateur ; la logique des boucles est testee avec un faux LLM et un faux Maven."),
          PageBreak(),
          P("4.3 Les agents", h2),
          P("Chaque agent est un role : un prompt systeme et ses reglages (modele, temperature, longueur de reponse)."),
          table([["Agent", "Role", "Entree", "Sortie"],
                 ["GENERALIST", "Ecrit le test (mode SINGLE)", "Code, Javadoc, contexte", "Classe de test complete"],
                 ["ANALYZER -> WRITER -> REVIEWER", "Mode MULTI : analyse, ecriture, relecture",
                  "Code + analyse", "Classe de test relue"],
                 ["FIXER", "Corrige un test qui ne compile pas ou echoue", "Erreurs reelles + verdicts du JUGE",
                  "Verdict par methode + test corrige"],
                 ["JUGE (oracle)", "Dit qui a tort quand un test echoue", "Specification seule (code cache) + echec",
                  "CODE ou TEST + citation"],
                 ["LOCALISATEUR", "Dit si un mutant survivant corrige un bug", "Ligne actuelle, ligne mutee, specification",
                  "MUTANT / ORIGINAL / SAME + citation"]],
                [3.6 * cm, 4.2 * cm, 4.2 * cm, 4 * cm]),
          P("Le JUGE ne voit pas le code : s'il le lisait, il trouverait toujours que le code fait ce qu'il fait. "
            "C'est la traduction directe du probleme de l'oracle.", small),
          P("4.4 Boucle executer -> juger -> corriger", h2),
          loop_drawing(),
          *B(["<b>Reparations sans IA</b> avant chaque execution : imports, constantes, pas de " + C("@Mock") +
              " sur un objet valeur ni sur la classe testee. Elles ne consomment pas de tentative.",
              "<b>JUGE</b> pour chaque methode en echec ; <b>FIXER</b> au plus 3 fois ; il ne doit jamais modifier une "
              "assertion conforme a la specification.",
              "<b>Elagage</b> : les methodes encore fausses sont retirees de la version livree, la version complete est "
              "gardee dans " + C("to-review/") + " : aucun test n'est supprime sans trace."]),
          PageBreak(),
          P("4.5 Controles sans IA sur les verdicts", h2),
          P("Un LLM se trompe souvent en accusant le code. Chaque accusation est verifiee mecaniquement :"),
          table([["Controle", "Regle"],
                 ["Citation exacte", "Un verdict CODE n'est retenu que si la phrase citee existe mot pour mot dans la Javadoc."],
                 ["Preuve par l'exemple", "Si le test utilise un exemple cite par la specification (meme dans un @CsvSource), "
                                          "un verdict TEST est renverse en CODE."],
                 ["Sens de l'exemple", "La specification et le test doivent attendre la meme chose pour cet exemple "
                                       "(valide / invalide)."],
                 ["Confirmation par l'execution", "Une correction proposee est appliquee dans la copie du projet ; elle n'est "
                                                  "retenue que si elle fait passer les tests qui revelaient le bug."],
                 ["Coherence", "Une ligne n'a qu'une correction : des variantes contradictoires sont toutes rejetees."]],
                [4 * cm, 12 * cm]),
          P("4.6 Qualite des tests et localisation des bugs", h2),
          *B(["<b>Couverture</b> (JaCoCo) : lignes et branches de la classe testee.",
              "<b>Mutation</b> (PIT) : un mutant survit si aucun test n'echoue. Les survivants sont renvoyes a l'ecrivain "
              "pour un tour d'amelioration ; la nouvelle version n'est gardee que si elle tue plus de mutants.",
              "<b>Constat important</b> : la mutation mesure la fidelite au code <i>actuel</i>. Des tests qui passent sur "
              "un code bugge ne peuvent pas tuer le mutant qui <i>corrige</i> le bug. Un mutant qui survit a des tests "
              "forts est donc un indice de bug.",
              "<b>Localisation</b> : pour chaque mutant survivant, la ligne mutee est reconstruite sans IA, le "
              "LOCALISATEUR dit si elle respecte mieux la specification (citation verifiee), puis la correction est "
              "confirmee en relancant les tests qui revelaient le bug."]),
          P("Exemple reel (B5) : la ligne " + C("length() &lt;= LONGUEUR_MIN") + " a pour mutant survivant " +
            C("length() &lt; LONGUEUR_MIN") + ", exactement la correction ; appliquee, elle fait passer l'IBAN "
            "norvegien de 15 caracteres que la specification declare valide.", note),
          PageBreak()]

# 5. Realisation
story += [P("5. Realisation", h1),
          P("5.1 Technologies", h2),
          table([["Besoin", "Choix"],
                 ["Application", "Java 17, Spring Boot 3, API REST, Swagger UI"],
                 ["Lecture de l'historique et du code", "JGit (code lu au commit demande), JavaParser (analyse et modification)"],
                 ["LLM", "Ollama en local (qwen2.5-coder 3b / 7b) ou Groq, API compatible OpenAI (openai/gpt-oss-120b)"],
                 ["Execution des tests", "Maven + Surefire dans une copie isolee du projet cible"],
                 ["Qualite", "JaCoCo (couverture), PIT (mutation), lances sans modifier le pom du projet cible"],
                 ["Tests de QAgent", "JUnit 5, Mockito, AssertJ ; faux serveurs HTTP pour les LLM ; vrai Maven"]],
                [5 * cm, 11 * cm]),
          P("5.2 Configuration par profils", h2),
          table([["Profil", "LLM", "Usage"],
                 ["(defaut)", "Ollama, qwen2.5-coder:7b", "Machine locale avec un bon GPU"],
                 ["dev", "Ollama, 3b (ecrivain, FIXER) et 7b (JUGE, LOCALISATEUR)", "Petit GPU (4 Go), essais rapides"],
                 ["groq", "Groq, openai/gpt-oss-120b", "Meilleurs resultats ; cle dans un fichier local ignore par git"]],
                [2.5 * cm, 7 * cm, 6.5 * cm]),
          P("5.3 Projet de demonstration : banque-app", h2),
          P("Application Spring Boot (comptes, depots, retraits, virements, API REST) sans aucun test, avec 9 bugs "
            "injectes. Les regles metier sont ecrites dans la Javadoc. Des tests de reference (un par bug) servent de "
            "verite terrain."),
          table([["Bug", "Classe", "Regle violee", "Type"],
                 ["B1", "CompteService.retirer", "Atteindre exactement la limite de decouvert est autorise", "Valeur limite"],
                 ["B2", "CalculateurFrais", "Frais COURANT plafonnes a 5,00 EUR", "Regle oubliee"],
                 ["B3", "CompteService.virer", "Virement vers le meme compte interdit (comparaison de Long)", "Piege Java"],
                 ["B4", "CalculateurInterets", "interets = solde x taux x jours/365 (division entiere)", "Calcul"],
                 ["B5", "ValidateurIban", "Longueur de 15 a 34 caracteres inclus", "Valeur limite"],
                 ["B6", "CompteService.deposer", "Montant strictement positif (0 accepte)", "Valeur limite"],
                 ["B7", "CompteService.derniersMouvements", "Si n depasse la taille, tout retourner", "Hors limites"],
                 ["B8", "CompteService.virer", "Montant strictement positif (BigDecimal.equals)", "Piege BigDecimal"],
                 ["B9", "GestionErreurs", "Compte inexistant : HTTP 404 (et non 500)", "Integration"]],
                [1.2 * cm, 4.4 * cm, 7.6 * cm, 2.8 * cm]),
          P("5.4 Tests de QAgent lui-meme", h2),
          P("<b>167 tests unitaires et 33 tests d'integration</b> (" + C("mvn verify") + ") : boucles avec un faux LLM, "
            "reparations JavaParser, analyse des rapports Maven, JGit sur un depot temporaire, adaptateurs Ollama et Groq "
            "contre un faux serveur HTTP, et Maven reel sur un mini projet (y compris classes @Nested et correction "
            "appliquee puis restauree). Chaque defaut trouve pendant les essais a donne un test de non-regression."),
          PageBreak()]

# 6. Evaluation
story += [P("6. Evaluation", h1),
          P("6.1 Protocole", h2),
          *B(["QAgent est lance sur banque-app ; les tests produits sont copies dans le projet et executes.",
              "Methode de type Defects4J : le bug Bi est <b>detecte</b> si au moins un test echoue sur la version buggee "
              "et passe sur la version ou seul Bi est corrige (script " + C("scripts/evaluer.py") + ").",
              "Mesures : fichiers qui compilent, methodes livrees, bugs detectes, faux positifs (bugs signales qui n'en "
              "sont pas), couverture, score de mutation, duree.",
              "Chaque modification de QAgent est validee par un nouvel essai (21 essais au total, journal complet dans "
              + C("docs/RESULTATS.md") + ")."]),
          P("6.2 Progression au fil des essais", h2),
          table([["Essai", "Changement", "Resultat"],
                 ["0", "Generation seule, modele 3b", "0/2 fichiers compilent, 0 bug"],
                 ["3-8", "Boucle executer -> corriger, reparations sans IA", "Premiers tests PASSED, B4 trouve"],
                 ["9-11", "JUGE en 3b", "19 bugs signales, 4 vrais, <b>15 faux positifs</b>"],
                 ["12", "JUGE en 7b", "0 bug signale : trop prudent"],
                 ["15", "Citation verifiee + exemples de la specification", "B5 signale, <b>0 faux positif</b>"],
                 ["16", "JaCoCo + PIT + tour sur les mutants", "Mutation <b>45 % -> 81 %</b>"],
                 ["17-18", "Localisation par les mutants + controles", "Ligne de B5 trouvee"],
                 ["19", "Tout banque-app, modele local", "4/12 compilent, B5 seul : le modele est le frein"],
                 ["20", "Groq (gpt-oss-120b)", "11/12 compilent, B2 B4 B5 detectes ; defaut @Nested decouvert"],
                 ["<b>21</b>", "<b>Grand test final</b> (Groq, @Nested corrige)",
                  "<b>11/12, 97 methodes, B2 B4 B5 detectes et signales, B1 B5 B6 localises</b>"]],
                [1.5 * cm, 6.5 * cm, 8 * cm], shades=[(10, 2, GOOD)]),
          Spacer(1, 6),
          P("6.3 Modele local contre modele externe (meme pipeline)", h2),
          bars_drawing(),
          P("Essai 19 (Ollama, 3b/7b, 48 min) contre essai 21 (Groq, 120b, 17 min 37 s). Le pipeline est identique : "
            "l'ecart mesure l'effet du modele.", small),
          PageBreak(),
          P("6.4 Resultat final bug par bug (essai 21)", h2),
          table([["Bug", "Detecte par un test", "Signale par QAgent", "Ligne localisee", "Bilan"],
                 ["B1", "non", "non", "<b>oui</b> (ligne 106, correction exacte)", "localise"],
                 ["B2", "<b>oui</b>", "<b>oui</b> (plafond 5,00 EUR)", "non (oubli : rien a muter)", "trouve"],
                 ["B3", "non", "non", "non", "manque"],
                 ["B4", "<b>oui</b>", "<b>oui</b> (0.00 au lieu des interets)", "non", "trouve"],
                 ["B5", "<b>oui</b>", "<b>oui</b> (exemple norvegien)", "<b>oui, confirme par execution</b>", "trouve"],
                 ["B6", "non", "non", "<b>oui</b> (ligne 88, correction exacte)", "localise"],
                 ["B7", "non", "non", "non", "manque"],
                 ["B8", "non", "non", "non", "manque"],
                 ["B9", "non", "non", "non", "manque"]],
                [1.2 * cm, 3 * cm, 4.2 * cm, 4.6 * cm, 3 * cm],
                shades=[(1, 4, MID), (2, 4, GOOD), (3, 4, BAD), (4, 4, GOOD), (5, 4, GOOD), (6, 4, MID),
                        (7, 4, BAD), (8, 4, BAD), (9, 4, BAD)]),
          Spacer(1, 6),
          table([["Mesure (essai 21)", "Valeur"],
                 ["Fichiers generes / qui compilent", "12 / 11"],
                 ["Methodes de test", "97"],
                 ["PASSED / SUSPECTED_BUG / COMPILE_ERROR", "6 / 5 / 1"],
                 ["Bugs detectes / trouves ou localises", "3/9 / <b>5/9</b>"],
                 ["Signalements hors des 9 bugs", "1 a verifier (NullPointerException au lieu de 400 dans le controleur)"],
                 ["Couverture des lignes", "73 a 100 % (calculateurs, IBAN), 57 a 78 % (CompteService)"],
                 ["Score de mutation", "45 a 100 % selon la classe"],
                 ["Duree", "17 min 37 s (limite gratuite Groq : 8000 tokens/min)"]],
                [7 * cm, 9 * cm]),
          P("6.5 Analyse", h2),
          *B(["<b>Fiabilite de l'oracle</b> : grace aux controles sans IA, depuis l'essai 15 les tests signales SUSPECTED_BUG "
              "correspondent a des bugs connus (contre 15 faux sur 19 au depart), sauf un cas hors liste a verifier. "
              "Les emplacements non confirmes par l'execution restent moins surs (un faux emplacement a l'essai 19).",
              "<b>Rappel encore limite</b> : 4 bugs ne sont pas atteints (B3, B7, B8, B9). B3 et B8 sont des pieges du langage (comparaison "
              "de Long, BigDecimal.equals) qu'un test ne revele que s'il choisit la bonne valeur ; B9 demande un test "
              "d'integration qui verifie le code HTTP d'un compte inexistant, que les tests generes n'ont pas revele.",
              "<b>Mutation et omission</b> : a l'essai 16, CalculateurFrais avait 100 % de mutants tues sans que B2 (plafond "
              "oublie) soit detecte : un oubli n'a aucune ligne a muter. B2 est trouve par un test ecrit d'apres la "
              "specification (essai 21).",
              "<b>Effet du modele</b> : le petit modele local echoue d'abord a la compilation ; un grand modele leve ce "
              "frein. Les controles sans IA rendent le systeme sur quel que soit le modele."]),
          PageBreak()]

# 7. Problemes rencontres
story += [P("7. Problemes rencontres et solutions", h1),
          P("Les essais ont revele des defauts que des tests unitaires seuls n'auraient pas montres. Chacun a ete "
            "corrige et couvert par un test de non-regression."),
          table([["Probleme observe", "Cause", "Solution"],
                 ["Le modele boucle jusqu'au timeout (essai 0)", "Pas de limite de longueur de reponse",
                  "Option max-tokens par role"],
                 ["15 faux bugs sur 19 (essais 9-11)", "Le petit modele accuse le code sans preuve",
                  "JUGE en 7b, citation exacte verifiee, preuve et sens de l'exemple"],
                 ["Le JUGE recopie l'exemple du prompt (essai 14)", "Exemple trop realiste dans le prompt",
                  "Format neutre avec des emplacements &lt;...&gt;"],
                 ["Variantes contradictoires approuvees (essai 17)", "Le LOCALISATEUR approuve &lt; 0 et &gt; 0",
                  "Controle de coherence : une ligne, une correction"],
                 ["Vraie correction de B5 rejetee (essai 18)", "Deux conditions sur une meme ligne",
                  "Confirmation par l'execution de la correction"],
                 ["Imports perdus, 8/12 ne compilent pas (essai 19)",
                  "Le FIXER reecrit le fichier ; reparations plafonnees pour toute la session",
                  "Reparations relancees a chaque nouvelle version"],
                 ["\"PASSED (0 tests)\" (essai 20)", "Les classes @Nested n'etaient ni executees ni lues",
                  "Motif -Dtest=XxxTest*, lecture de tous les rapports ; 0 test n'est jamais PASSED"],
                 ["Debit limite par Groq (HTTP 429)", "Offre gratuite : 8000 tokens par minute",
                  "Attente du delai Retry-After puis nouvelle tentative"]],
                [5 * cm, 5.5 * cm, 5.5 * cm]),
          P("Lecon principale : un agent de test doit lui-meme etre teste. Plusieurs defauts (0 test classe PASSED, "
            "imports perdus) faisaient croire a de bons resultats ; seule l'evaluation contre des bugs connus les a "
            "reveles.", note),
          PageBreak()]

# 8. Limites et perspectives
story += [P("8. Limites et perspectives", h1),
          P("Limites", h2),
          *B(["<b>Rappel</b> : 5 bugs sur 9 trouves ou localises ; les pieges du langage (B3, B8), le cas hors limites (B7) et le bug d'integration "
              "HTTP (B9) ne sont pas atteints.",
              "<b>Un seul projet d'evaluation</b>, de petite taille ; un seul lancement par configuration pour l'essai "
              "final (les resultats d'un LLM varient d'un lancement a l'autre).",
              "<b>Dependance au modele</b> : avec un petit modele local, la plupart des tests des classes complexes ne "
              "compilent pas.",
              "<b>Reponses coupees</b> sur les grosses classes (CompteControllerTest).",
              "<b>Specification requise</b> : l'oracle repose sur la Javadoc ; sans regles ecrites, QAgent ne peut que "
              "figer le comportement actuel.",
              "Projets Maven seulement ; le code du projet cible est execute (projets de confiance) et, avec Groq, envoye "
              "a un service externe."]),
          P("Perspectives", h2),
          *B(["Generer les tests methode par methode pour les grosses classes (plus de reponse coupee).",
              "Evaluation complete prevue au plan : 4 configurations (SINGLE, MULTI, + execution, + mutation), 3 "
              "lancements chacune, moyenne et ecart.",
              "Autres projets cibles (par exemple des bugs reels issus de Defects4J).",
              "Confirmer aussi les emplacements trouves sur des tests PASSED (B1, B6) en generant un test cible.",
              "Integration continue : lancer QAgent a chaque commit (non-regression)."]),
          P("9. Conclusion", h1),
          P("QAgent montre qu'un agent LLM peut produire des tests qui <b>trouvent de vrais bugs</b>, et pas seulement des "
            "tests qui passent, a une condition : ne jamais faire confiance au LLM seul. L'execution reelle elimine les "
            "tests qui ne compilent pas, l'oracle fonde sur la specification evite de figer les bugs, et des controles "
            "mecaniques (citation exacte, exemples de la specification, confirmation par l'execution) suppriment les "
            "fausses accusations. Sur banque-app, la version finale livre 97 methodes de test, detecte 3 bugs et en "
            "localise 2 autres a la ligne pres ; parmi les tests signales comme revelant un bug, aucun faux bug "
            "(un cas hors liste reste a verifier)."),
          P("Le projet relie directement les notions du cours : boite noire (specification), boite blanche (couverture), "
            "analyse de mutation (qualite des tests et localisation des bugs), probleme de l'oracle et tests de "
            "non-regression. Il montre aussi leurs limites : la mutation mesure la fidelite au code actuel, pas sa "
            "justesse, et ne voit pas les fautes par omission."),
          PageBreak()]

# Annexes
story += [P("Annexe A. Utilisation", h1),
          P("Avec Groq : creer " + C("qagent-secrets.properties") + " a la racine (ligne " +
            C("qagent.openai.api-key=...") + "), puis :"),
          P("mvn package -DskipTests<br/>"
            "java -jar target/qagent-1.0.0.jar --spring.profiles.active=groq<br/><br/>"
            "curl -X POST http://localhost:8080/api/v1/qagent/generate -H \"Content-Type: application/json\" "
            "-d \"{\\\"repositoryPath\\\": \\\"C:/.../banque-demo\\\", \\\"mode\\\": \\\"SINGLE\\\"}\"<br/><br/>"
            "python scripts/evaluer.py qagent-output/banque-demo/&lt;date&gt;", code),
          P("Annexe B. Sortie produite", h2),
          P("qagent-output/&lt;projet&gt;/&lt;date&gt;/<br/>"
            "&nbsp;&nbsp;unit/, integration/&nbsp;&nbsp;&nbsp;&nbsp;tests valides (a copier dans src/test/java)<br/>"
            "&nbsp;&nbsp;suspected-bugs/&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;tests qui revelent un bug<br/>"
            "&nbsp;&nbsp;rejected/&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;"
            "tests non corriges + .error.txt<br/>"
            "&nbsp;&nbsp;to-review/&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;&nbsp;"
            "versions completes des tests elagues<br/>"
            "&nbsp;&nbsp;report/qagent-report.md, .json&nbsp;&nbsp;statuts, couverture, mutation, bugs suspectes", code),
          table([["Statut", "Signification"],
                 ["PASSED", "compile et passe"],
                 ["SUSPECTED_BUG", "echoue a cause d'un bug probable du code (assertions gardees)"],
                 ["FAILED / COMPILE_ERROR", "n'a pas pu etre corrige"]],
                [4.5 * cm, 11.5 * cm]),
          P("Annexe C. Plan de soutenance (5 minutes de demonstration)", h2),
          *B(["Montrer banque-app et un bug dans le code (B5 : un IBAN norvegien de 15 caracteres refuse).",
              "Lancer QAgent sur 2 ou 3 classes (quelques minutes avec Groq).",
              "Montrer un test corrige automatiquement, le score de mutation et un bug suspecte avec sa citation.",
              "Montrer la ligne localisee et confirmee : " + C("&lt;= LONGUEUR_MIN") + " -> " + C("&lt; LONGUEUR_MIN") + ".",
              "Finir sur le tableau de l'evaluation (chapitre 6)."]),
          P("Annexe D. Documents du depot", h2),
          table([["Document", "Contenu"],
                 ["README.md", "Installation et utilisation"],
                 ["docs/QAgent-agents-pipeline.pdf", "Detail des agents et du pipeline"],
                 ["docs/RESULTATS.md", "Journal des 21 essais, avec tous les chiffres"],
                 ["docs/PLAN.md", "Plan initial du projet"],
                 ["demo/BUGS.md", "Les 9 bugs, regles violees et corrections"]],
                [6 * cm, 10 * cm])]


def on_page(c, doc):
    c.saveState()
    c.setFont("Arial", 7.5)
    c.setFillColor(MUTED)
    if doc.page > 1:
        c.drawString(2 * cm, 1.2 * cm, "QAgent - synthese du projet")
        c.drawRightString(A4[0] - 2 * cm, 1.2 * cm, str(doc.page))
    c.restoreState()


doc = SimpleDocTemplate(OUT, pagesize=A4, leftMargin=2 * cm, rightMargin=2 * cm, topMargin=1.8 * cm,
                        bottomMargin=1.8 * cm, title="QAgent - synthese du projet", author="Haroun")
doc.build(story, onFirstPage=on_page, onLaterPages=on_page)
print("ok", OUT)
