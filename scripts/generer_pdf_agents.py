# Auteur : helmi soudana / QAgent
# Genere docs/QAgent-agents-pipeline.pdf (polices Arial et Consolas de Windows).
# Usage : python scripts/generer_pdf_agents.py
from pathlib import Path
from reportlab.lib.pagesizes import A4
from reportlab.lib import colors
from reportlab.lib.units import cm
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.platypus import (SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak,
                                KeepTogether)
from reportlab.graphics.shapes import Drawing, Rect, String, Line, Polygon
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont

pdfmetrics.registerFont(TTFont("Arial", "C:/Windows/Fonts/arial.ttf"))
pdfmetrics.registerFont(TTFont("Arial-Bold", "C:/Windows/Fonts/arialbd.ttf"))
pdfmetrics.registerFont(TTFont("Arial-Italic", "C:/Windows/Fonts/ariali.ttf"))
pdfmetrics.registerFont(TTFont("Consolas", "C:/Windows/Fonts/consola.ttf"))
from reportlab.lib.fonts import addMapping
addMapping("Arial", 0, 0, "Arial"); addMapping("Arial", 1, 0, "Arial-Bold"); addMapping("Arial", 0, 1, "Arial-Italic")

OUT = str(Path(__file__).resolve().parent.parent / "docs" / "QAgent-agents-pipeline.pdf")
INK = colors.HexColor("#1f2933"); MUTED = colors.HexColor("#5b6670")
ACCENT = colors.HexColor("#2f5d8a"); LIGHT = colors.HexColor("#e8eef5")
AI = colors.HexColor("#fbe9d0"); AI_LINE = colors.HexColor("#c9822b")
NOAI = colors.HexColor("#dcefe0"); NOAI_LINE = colors.HexColor("#3c8a52")
TOOL = colors.HexColor("#e6e3f3"); TOOL_LINE = colors.HexColor("#6a5fa8")

ss = getSampleStyleSheet()
base = ParagraphStyle("b", parent=ss["Normal"], fontName="Arial", fontSize=10, leading=14, textColor=INK)
small = ParagraphStyle("s", parent=base, fontSize=8.5, leading=11.5)
cell = ParagraphStyle("c", parent=base, fontSize=8.5, leading=11)
cellb = ParagraphStyle("cb", parent=cell, fontName="Arial-Bold")
h1 = ParagraphStyle("h1", parent=base, fontName="Arial-Bold", fontSize=16, leading=20, textColor=ACCENT,
                    spaceBefore=6, spaceAfter=8)
h2 = ParagraphStyle("h2", parent=base, fontName="Arial-Bold", fontSize=12, leading=16, textColor=INK,
                    spaceBefore=10, spaceAfter=4)
bullet = ParagraphStyle("bl", parent=base, leftIndent=12, bulletIndent=2)
code = ParagraphStyle("code", parent=base, fontName="Consolas", fontSize=8.5, leading=11, backColor=LIGHT,
                      borderPadding=6, leftIndent=6, rightIndent=6, spaceBefore=4, spaceAfter=8)


def P(t, s=base): return Paragraph(t, s)
def B(items): return [Paragraph(i, bullet, bulletText="•") for i in items]


def table(rows, widths, header=True):
    data = [[P(c, cellb if (header and r == 0) else cell) for c in row] for r, row in enumerate(rows)]
    t = Table(data, colWidths=widths, repeatRows=1 if header else 0)
    st = [("GRID", (0, 0), (-1, -1), 0.4, colors.HexColor("#c5ccd3")),
          ("VALIGN", (0, 0), (-1, -1), "TOP"),
          ("TOPPADDING", (0, 0), (-1, -1), 3), ("BOTTOMPADDING", (0, 0), (-1, -1), 3)]
    if header:
        st.append(("BACKGROUND", (0, 0), (-1, 0), LIGHT))
    t.setStyle(TableStyle(st))
    return t


def box(d, x, y, w, h, title, sub, fill, line):
    d.add(Rect(x, y, w, h, rx=5, ry=5, fillColor=fill, strokeColor=line, strokeWidth=1))
    d.add(String(x + w / 2, y + h - 13, title, fontName="Arial-Bold", fontSize=8.5, textAnchor="middle", fillColor=INK))
    for i, s in enumerate(sub):
        d.add(String(x + w / 2, y + h - 25 - i * 10, s, fontName="Arial", fontSize=7, textAnchor="middle", fillColor=MUTED))


def arrow(d, x1, y1, x2, y2, label=None):
    d.add(Line(x1, y1, x2, y2, strokeColor=MUTED, strokeWidth=1))
    import math
    a = math.atan2(y2 - y1, x2 - x1); L = 5
    d.add(Polygon([x2, y2, x2 - L * math.cos(a - 0.4), y2 - L * math.sin(a - 0.4),
                   x2 - L * math.cos(a + 0.4), y2 - L * math.sin(a + 0.4)], fillColor=MUTED, strokeColor=MUTED))
    if label:
        d.add(String((x1 + x2) / 2 + 3, (y1 + y2) / 2 + 3, label, fontName="Arial-Italic", fontSize=6.5, fillColor=MUTED))


def legend(d, y):
    for i, (f, l, t) in enumerate([(AI, AI_LINE, "agent IA (Ollama)"), (NOAI, NOAI_LINE, "controle sans IA"),
                                   (TOOL, TOOL_LINE, "outil (git, Maven, JaCoCo, PIT)")]):
        x = 10 + i * 150
        d.add(Rect(x, y, 12, 9, fillColor=f, strokeColor=l))
        d.add(String(x + 17, y + 1, t, fontName="Arial", fontSize=7.5, fillColor=INK))


def pipeline_drawing():
    W, H = 480, 245
    d = Drawing(W, H)
    bw, bh = 140, 46
    xs = [10, 170, 330]
    # rangee 1
    r1 = H - 50
    box(d, xs[0], r1, bw, bh, "1. Historique git", ["JGit : commits, fichiers", "ajoutes / modifies"], TOOL, TOOL_LINE)
    box(d, xs[1], r1, bw, bh, "2. Lecture du code", ["au commit demande,", "JavaParser + Javadoc"], TOOL, TOOL_LINE)
    box(d, xs[2], r1, bw, bh, "3. Contexte", ["pom, signatures, diff,", "tests existants"], NOAI, NOAI_LINE)
    arrow(d, xs[0] + bw, r1 + bh / 2, xs[1], r1 + bh / 2)
    arrow(d, xs[1] + bw, r1 + bh / 2, xs[2], r1 + bh / 2)
    # rangee 2 (droite -> gauche)
    r2 = r1 - 80
    box(d, xs[2], r2, bw, bh, "4. Generation", ["SINGLE : GENERALIST", "MULTI : 3 agents"], AI, AI_LINE)
    box(d, xs[1], r2, bw, bh, "5-6. Executer -> corriger", ["Maven + JUGE + FIXER", "+ reparations sans IA"], AI, AI_LINE)
    box(d, xs[0], r2, bw, bh, "7. Couverture", ["JaCoCo (tests PASSED", "et SUSPECTED_BUG)"], TOOL, TOOL_LINE)
    arrow(d, xs[2] + bw / 2, r1, xs[2] + bw / 2, r2 + bh)
    arrow(d, xs[2], r2 + bh / 2, xs[1] + bw, r2 + bh / 2)
    arrow(d, xs[1], r2 + bh / 2, xs[0] + bw, r2 + bh / 2)
    # rangee 3
    r3 = r2 - 80
    box(d, xs[0], r3, bw, bh, "8. Mutation", ["PIT + tour sur les", "mutants survivants"], TOOL, TOOL_LINE)
    box(d, xs[1], r3, bw, bh, "8b. Localisation", ["LOCALISATEUR + citation", "+ confirmation executee"], AI, AI_LINE)
    box(d, xs[2], r3, bw, bh, "9. Rapport", ["JSON + Markdown,", "dossiers par statut"], NOAI, NOAI_LINE)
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


story = []
# ---------- Page de titre
story += [Spacer(1, 3 * cm),
          P("QAgent", ParagraphStyle("t", parent=h1, fontSize=32, leading=38)),
          P("Les agents et le pipeline", ParagraphStyle("st", parent=h1, fontSize=18, textColor=INK)),
          Spacer(1, 10),
          P("Un agent de test autonome qui genere des tests Java avec des LLM locaux (Ollama), les execute, "
            "les corrige, mesure leur qualite par couverture et analyse de mutation, et distingue un test faux "
            "d'un vrai bug du code.", base),
          Spacer(1, 18),
          table([["Matiere", "Test et Validation"],
                 ["Technologies", "Java 17, Spring Boot 3, architecture hexagonale, JGit, JavaParser, Ollama "
                                  "(qwen2.5-coder 3b / 7b), Maven, JUnit 5, Mockito, JaCoCo, PIT"],
                 ["Projet cible de demonstration", "banque-app : 9 bugs injectes, tests de reference (oracle) "
                                                   "pour mesurer les bugs detectes"],
                 ["Etat", "Etapes 1 a 5 du plan faites ; essais 0 a 18 ; evaluation chiffree (etape 6) a venir"]],
                [4.5 * cm, 11.5 * cm], header=False),
          Spacer(1, 24),
          P("<b>Question centrale :</b> un agent LLM peut-il produire des tests qui <i>trouvent de vrais bugs</i>, "
            "et pas seulement des tests qui passent ?", base),
          PageBreak()]

# ---------- 1. Pipeline
story += [P("1. Le pipeline de bout en bout", h1),
          P("Une requete <font name='Consolas'>POST /api/v1/qagent/generate</font> donne le chemin d'un depot git "
            "Maven. QAgent traite chaque classe de production modifiee dans l'historique, puis ecrit les tests et "
            "un rapport. Le depot cible n'est jamais modifie : tout est execute dans une copie isolee extraite du "
            "commit analyse."),
          Spacer(1, 6), pipeline_drawing(), Spacer(1, 8),
          table([["Etape", "Ce qui se passe"],
                 ["1. Historique git", "JGit lit au plus <i>maxCommits</i> commits depuis <i>ref</i> (option <i>since</i>) "
                                       "et garde les fichiers Java de <font name='Consolas'>src/main/java</font> ajoutes ou modifies "
                                       "(filtre <i>include</i> optionnel)."],
                 ["2. Lecture du code", "Le code est lu <b>dans le commit</b>, pas dans le dossier de travail. JavaParser "
                                        "donne package, classe, type (controleur, service, repository...), methodes ; "
                                        "la Javadoc est extraite comme <b>specification</b>."],
                 ["3. Contexte", "Bibliotheques de test du pom, signatures des types du projet utilises, diff recent, "
                                 "test existant a completer. Evite les methodes et constructeurs inventes."],
                 ["4. Generation", "SINGLE : un agent GENERALIST. MULTI : ANALYZER -> ecrivain -> REVIEWER. "
                                   "Tests unitaires (*Test) et d'integration (*IT)."],
                 ["5-6. Executer et corriger", "Boucle executer -> juger -> corriger (section 3) : compilation, execution, "
                                               "verdict du JUGE, correction par le FIXER, au plus 3 fois."],
                 ["7. Couverture", "JaCoCo lance en ligne de commande (sans toucher au pom cible) : lignes et branches."],
                 ["8. Mutation", "PIT injecte de petits bugs ; les mutants survivants sont renvoyes a l'ecrivain "
                                 "(1 tour) puis au LOCALISATEUR pour localiser les bugs."],
                 ["9. Rapport", "qagent-report.json et .md : statut, corrections, couverture, score de mutation, "
                                "bugs suspectes et emplacements."]],
                [3.6 * cm, 12.4 * cm]),
          PageBreak()]

# ---------- 2. Agents
story += [P("2. Les agents", h1),
          P("Chaque agent est un <b>role</b> : un prompt systeme et des reglages propres (modele, temperature, "
            "taille de contexte, longueur maximale de reponse), configurables dans "
            "<font name='Consolas'>application.yml</font>. Tous tournent en local avec Ollama."),
          Spacer(1, 6),
          table([["Agent", "Quand", "Recoit", "Rend", "Reglages"],
                 ["<b>GENERALIST</b>", "Mode SINGLE", "Code, Javadoc, contexte", "Une classe de test complete",
                  "temp. 0.2"],
                 ["<b>ANALYZER</b>", "MULTI, 1er", "Code de la classe",
                  "Analyse : responsabilites, regles, cas limites, erreurs, collaborateurs a mocker (pas de code)",
                  "temp. 0.1"],
                 ["<b>UNIT_TEST_WRITER</b>", "MULTI ; tours de mutation", "Code + analyse (ou mutants survivants)",
                  "Tests JUnit 5 / Mockito / AssertJ sans Spring", "temp. 0.2"],
                 ["<b>INTEGRATION_TEST_WRITER</b>", "MULTI", "Code + analyse + type de classe",
                  "Tests @WebMvcTest, @DataJpaTest, @SpringBootTest... selon le type", "temp. 0.2"],
                 ["<b>REVIEWER</b>", "MULTI, dernier", "Test ecrit",
                  "Version relue : imports, noms, annotations, assertions inutiles", "temp. 0.0"],
                 ["<b>FIXER</b>", "Test qui ne compile pas ou echoue", "Erreurs reelles (ligne, message), verdicts du JUGE",
                  "Verdict par methode (BUG / TEST_ERROR) + test corrige", "temp. 0.1"],
                 ["<b>JUDGE</b> (oracle)", "Chaque methode en echec", "Specification seule (code cache) + echec observe",
                  "CODE ou TEST + citation exacte de la specification", "temp. 0.0, 300 tokens"],
                 ["<b>LOCALIZER</b>", "Chaque mutant survivant", "Ligne actuelle, ligne mutee, specification",
                  "MUTANT / ORIGINAL / SAME + citation", "temp. 0.0, 300 tokens"]],
                [4.4 * cm, 2.5 * cm, 3.3 * cm, 3.9 * cm, 1.9 * cm]),
          Spacer(1, 8),
          P("Modeles utilises", h2),
          *B(["Profil par defaut : <font name='Consolas'>qwen2.5-coder:7b</font> pour tous les roles.",
              "Profil <i>dev</i> (GPU de 4 Go) : ecrivain et FIXER en <font name='Consolas'>qwen2.5-coder:3b</font> "
              "(rapides) ; JUGE et LOCALISATEUR en 7b : leurs reponses sont tres courtes, donc peu couteuses, et leur "
              "precision compte plus.",
              "Un role non configure utilise <font name='Consolas'>qagent.ollama.default-model</font>."]),
          P("Pourquoi le JUGE ne voit pas le code", h2),
          P("C'est le <b>probleme de l'oracle</b> : si le juge lisait le code, il trouverait toujours que le code fait "
            "ce qu'il fait. Il ne recoit que la Javadoc et l'echec observe, et doit dire si la valeur attendue par le "
            "test est celle de la specification. Pour la meme raison, le LOCALISATEUR ne compare que deux versions "
            "d'une ligne a la specification."),
          PageBreak()]

# ---------- 3. Boucle
story += [P("3. La boucle executer -> juger -> corriger", h1),
          P("Coeur du projet : un test n'est livre que s'il compile et passe, sauf s'il revele un bug probable."),
          Spacer(1, 4), loop_drawing(), Spacer(1, 6),
          *B(["<b>Copie isolee</b> : le projet est extrait du commit analyse dans un dossier temporaire ; QAgent verifie "
              "d'abord qu'il compile sans les nouveaux tests, puis lance <font name='Consolas'>mvn test -Dtest=XxxTest</font> "
              "et lit les rapports Surefire.",
              "<b>Reparations sans IA</b> avant chaque execution (JavaParser) : imports manquants, constantes prefixees "
              "par leur classe, pas de <font name='Consolas'>@Mock</font> sur un objet valeur (BigDecimal, enum...), "
              "<font name='Consolas'>@Mock</font> de la classe testee remplace par la vraie classe, "
              "<font name='Consolas'>when(variable)</font> transforme en affectation. Elles ne comptent pas comme tentative.",
              "<b>JUGE</b> pour chaque methode en echec (au plus 6 par execution). Les erreurs forcement dues au test "
              "(mauvais usage de JUnit ou Mockito) ne lui sont pas soumises.",
              "<b>FIXER</b> : recoit les vraies erreurs et les verdicts ; ne doit jamais changer une assertion conforme "
              "a la specification. Au plus <font name='Consolas'>max-fix-attempts</font> = 3 corrections ; arret si plus "
              "aucun progres.",
              "<b>Elagage</b> : a la fin, les methodes encore en echec (hors bugs) sont retirees de la version livree, qui "
              "est re-executee. La version complete est gardee dans <font name='Consolas'>to-review/</font> : "
              "aucun test n'est supprime sans trace."]),
          P("Controles sans IA sur les verdicts du JUGE", h2),
          P("Un petit modele accuse souvent le code a tort (essais 9 a 11 : 15 faux bugs sur 19 signales). "
            "Ses verdicts sont donc verifies mecaniquement :"),
          table([["Controle", "Regle"],
                 ["Citation exacte", "Un verdict CODE n'est retenu que si la citation existe mot pour mot dans la specification."],
                 ["Preuve par l'exemple", "Si le test utilise un exemple cite par la specification (y compris dans une "
                                          "ligne de @CsvSource), un verdict TEST est renverse en CODE."],
                 ["Sens de l'exemple", "La phrase de la specification (\"Exemples valides : ...\") et le test (isTrue(), "
                                       "ligne \"..., true\") doivent attendre la meme chose."]],
                [3.6 * cm, 12.4 * cm]),
          Spacer(1, 6),
          P("Resultat (bilan du JUGE) : avec ces controles, <b>1 bug signale, 1 vrai, 0 faux positif</b> (essais 15 et 18), "
            "contre 15 faux positifs sur 19 sans controle.", small),
          PageBreak()]

# ---------- 4. Qualite et localisation
story += [P("4. Qualite des tests et localisation des bugs", h1),
          P("Couverture et mutation", h2),
          *B(["<b>JaCoCo</b> mesure la couverture des lignes et des branches de la classe testee.",
              "<b>PIT</b> genere des mutants (ex. <font name='Consolas'>&lt;=</font> devient <font name='Consolas'>&lt;</font>). "
              "Un mutant <i>survit</i> si aucun test n'echoue : il revele un comportement non verifie.",
              "<b>Tour d'amelioration</b> : l'ecrivain recoit les mutants survivants (ligne, description, code) et ajoute "
              "des tests ; la nouvelle version repasse par la boucle executer -> corriger et n'est gardee que si elle "
              "passe et tue plus de mutants. Essai 16 : 45 % -> <b>81 %</b> de mutants tues.",
              "Un test <b>SUSPECTED_BUG</b> est mesure <b>sans ses methodes qui revelent le bug</b> (le reste passe), "
              "sans tour d'amelioration ; le test livre reste complet."]),
          P("Constat : la mutation mesure la fidelite au code actuel, pas la justesse", h2),
          P("Des tests qui passent sur du code bugge ne peuvent pas tuer le mutant qui <i>corrige</i> le bug. "
            "Un mutant qui survit a des tests forts est donc un <b>indice de bug</b>. Exemple reel : sur "
            "<font name='Consolas'>ValidateurIban</font>, le mutant survivant <font name='Consolas'>&lt;= 15</font> -> "
            "<font name='Consolas'>&lt; 15</font> est exactement la correction du bug B5. A l'inverse, un bug par "
            "<i>omission</i> (plafond de frais oublie, B2) n'a aucune ligne a muter."),
          P("Localisation des bugs (LOCALISATEUR)", h2),
          table([["Etape", "Detail"],
                 ["1. Ligne mutee", "Reconstruite sans IA a partir de la description PIT (une variante par operateur de la ligne)."],
                 ["2. LOCALISATEUR", "Dit, d'apres la specification seule, si la ligne mutee est plus conforme (MUTANT). "
                                     "Retenu seulement si sa citation existe dans la specification."],
                 ["3. Confirmation par l'execution", "Pour un test SUSPECTED_BUG : la correction est ecrite dans la copie du "
                                                     "projet et le test est relance. Confirmee si des cas en echec passent "
                                                     "et qu'aucune autre methode n'echoue ; sinon ecartee."],
                 ["4. Coherence", "Une ligne n'a qu'une correction : si plusieurs variantes d'une ligne restent approuvees, "
                                  "toutes sont rejetees."]],
                [4 * cm, 12 * cm]),
          Spacer(1, 6),
          P("Pourquoi la confirmation : a l'essai 18 le LOCALISATEUR a approuve sur la meme ligne la vraie correction "
            "(<font name='Consolas'>&lt; LONGUEUR_MIN</font>) et une variante fausse (<font name='Consolas'>&gt;= LONGUEUR_MAX</font>) ; "
            "le controle de coherence a rejete les deux. Relancer le test departage : seule la vraie correction fait passer "
            "l'IBAN norvegien de 15 caracteres.", small),
          PageBreak()]

# ---------- 5. Statuts, sortie, architecture
story += [P("5. Statuts, sortie et architecture", h1),
          P("Statuts d'un test", h2),
          table([["Statut", "Signification", "Dossier de sortie"],
                 ["PASSED", "compile et passe", "unit/, integration/"],
                 ["SUSPECTED_BUG", "echoue a cause d'un bug probable du code (assertions gardees)", "suspected-bugs/"],
                 ["FAILED", "echoue encore apres les corrections", "rejected/ (+ .error.txt)"],
                 ["COMPILE_ERROR", "ne compile toujours pas", "rejected/"],
                 ["NOT_RUN", "execution desactivee ou impossible", "unit/, integration/"]],
                [3.2 * cm, 8.3 * cm, 4.5 * cm]),
          Spacer(1, 4),
          P("Les methodes retirees par l'elagage sont gardees dans <font name='Consolas'>to-review/</font>. "
            "Rapports : <font name='Consolas'>report/qagent-report.json</font> et <font name='Consolas'>.md</font>.", small),
          P("Architecture hexagonale", h2),
          P("<font name='Consolas'>com.qagent.domain/</font>  modeles et regles, sans framework<br/>"
            "<font name='Consolas'>com.qagent.application/</font>  cas d'utilisation, boucles, prompts, Java pur<br/>"
            "&nbsp;&nbsp;&nbsp;ports sortants : GitHistory, SourceCodeReader, LlmAgent, TestRunner, QualityAnalyzer, "
            "TestCodeEditor, TestRepair, TestOutput<br/>"
            "<font name='Consolas'>com.qagent.infrastructure/</font>  adaptateurs : REST, JGit, Ollama, Maven "
            "(Surefire, JaCoCo, PIT), JavaParser, fichiers", code),
          P("Regle de dependance : infrastructure -> application -> domain, jamais l'inverse. La logique de la boucle "
            "est donc testable avec un faux LLM et un faux Maven (166 tests unitaires, 25 tests d'integration)."),
          P("Ce que le systeme apporte par rapport a un simple prompt", h2),
          table([["Probleme d'un LLM seul", "Reponse de QAgent"],
                 ["Tests qui ne compilent pas (essai 0 : 0/2)", "Execution reelle + reparations sans IA + FIXER (essai 18 : 2/2)"],
                 ["Tests qui \"passent\" en figeant le bug", "JUGE sur la specification seule, assertions conformes jamais modifiees"],
                 ["Faux bugs signales par un petit modele", "Citation verifiee, preuve et sens de l'exemple : 0 faux positif"],
                 ["Tests faibles", "Couverture + mutation + tour sur les mutants survivants"],
                 ["Ou est le bug ?", "Mutants survivants + LOCALISATEUR + confirmation par l'execution"]],
                [6.5 * cm, 9.5 * cm]),
          P("Limites connues", h2),
          *B(["Petits modeles locaux : rappel encore faible (des vrais bugs juges TEST, recuperables dans to-review/).",
              "La preuve par l'exemple valide une methode parametree entiere des qu'une ligne cite la specification.",
              "Une classe de test entierement rejetee (FAILED) perd aussi ses cas qui revelaient un bug.",
              "Projets Maven seulement ; le mode execution lance le code du projet cible : projets de confiance uniquement."])]


def on_page(c, doc):
    c.saveState()
    c.setFont("Arial", 7.5); c.setFillColor(MUTED)
    if doc.page > 1:
        c.drawString(2 * cm, 1.2 * cm, "QAgent - agents et pipeline")
        c.drawRightString(A4[0] - 2 * cm, 1.2 * cm, str(doc.page))
    c.restoreState()


doc = SimpleDocTemplate(OUT, pagesize=A4, leftMargin=2 * cm, rightMargin=2 * cm, topMargin=1.8 * cm,
                        bottomMargin=1.8 * cm, title="QAgent - agents et pipeline", author="Haroun")
doc.build(story, onFirstPage=on_page, onLaterPages=on_page)
print("ok", OUT)
