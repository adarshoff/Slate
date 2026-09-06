"""NCERT book catalogue — class / subject / URL code.

Chapter PDFs are served as  https://ncert.nic.in/textbook/pdf/<code><NN>.pdf
(NN = 01, 02, ...). Mirror: https://archive.org/download/ncert-<code>/<code><NN>.pdf

Class prefix: a=1 b=2 c=3 d=4 e=5 f=6 g=7 h=8 i=9 j=10 k=11 l=12
Language:     e=English  h=Hindi  u=Urdu
"""

# (class, subject, book title, code, max chapters to probe, language)
STARTER = [
    (9,  "Science",        "Science",                       "iesc1", 16, "English"),
    (9,  "Mathematics",    "Mathematics",                   "iemh1", 16, "English"),
    (10, "Science",        "Science",                       "jesc1", 17, "English"),
    (10, "Mathematics",    "Mathematics",                   "jemh1", 16, "English"),
]

CORE = STARTER + [
    (6,  "Science",        "Science",                       "fesc1", 17, "English"),
    (6,  "Mathematics",    "Mathematics",                   "femh1", 15, "English"),
    (7,  "Science",        "Science",                       "gesc1", 19, "English"),
    (7,  "Mathematics",    "Mathematics",                   "gemh1", 16, "English"),
    (8,  "Science",        "Science",                       "hesc1", 19, "English"),
    (8,  "Mathematics",    "Mathematics",                   "hemh1", 17, "English"),
    (10, "Social Science", "India and the Contemporary World II", "jess3", 9, "English"),
    (10, "Social Science", "Contemporary India II",         "jess2", 8, "English"),
    (10, "Social Science", "Democratic Politics II",        "jess4", 9, "English"),
    (10, "Social Science", "Understanding Economic Development", "jess1", 6, "English"),
    (5,  "Mathematics",    "Math-Magic",                    "eemm1", 15, "English"),
    (5,  "Environmental Studies", "Looking Around",         "eeap1", 23, "English"),
    (4,  "Mathematics",    "Math-Magic",                    "demm1", 15, "English"),
    (3,  "Mathematics",    "Math-Magic",                    "cemm1", 15, "English"),
]

SENIOR = [
    (11, "Physics",     "Physics Part I",   "keph1", 9,  "English"),
    (11, "Physics",     "Physics Part II",  "keph2", 6,  "English"),
    (11, "Chemistry",   "Chemistry Part I", "kech1", 8,  "English"),
    (11, "Chemistry",   "Chemistry Part II","kech2", 6,  "English"),
    (11, "Biology",     "Biology",          "kebo1", 22, "English"),
    (11, "Mathematics", "Mathematics",      "kemh1", 16, "English"),
    (12, "Physics",     "Physics Part I",   "leph1", 8,  "English"),
    (12, "Physics",     "Physics Part II",  "leph2", 7,  "English"),
    (12, "Chemistry",   "Chemistry Part I", "lech1", 6,  "English"),
    (12, "Chemistry",   "Chemistry Part II","lech2", 5,  "English"),
    (12, "Biology",     "Biology",          "lebo1", 13, "English"),
    (12, "Mathematics", "Mathematics Part I","lemh1", 6, "English"),
    (12, "Mathematics", "Mathematics Part II","lemh2", 7,"English"),
]

FULL = CORE + SENIOR

SETS = {"starter": STARTER, "core": CORE, "senior": SENIOR, "full": FULL}
