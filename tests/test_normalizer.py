import sys, os
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from build.normalizer import normalizar, normalizar_universidad

def test_normalizar_minusculas():
    assert normalizar("CALCULO I") == "calculo i"

def test_normalizar_tildes():
    assert normalizar("ÁLGEBRA") == "algebra"
    assert normalizar("FÍSICA") == "fisica"
    assert normalizar("MATEMÁTICAS") == "matematicas"

def test_normalizar_caracteres_especiales():
    assert normalizar("CALCULO-I") == "calculo i"
    assert normalizar("FÍSICA (I)") == "fisica i"

def test_normalizar_espacios_multiples():
    assert normalizar("FISICA  I") == "fisica i"
    assert normalizar("  CALCULO   ") == "calculo"

def test_normalizar_vacio():
    assert normalizar("") == ""
    assert normalizar(None) == ""

def test_normalizar_universidad_caracteres_europeos():
    assert normalizar("ÉCOLE POLYTECHNIQUE") == "ecole polytechnique"
    assert normalizar("UNIVERSITÄT BERLIN") == "universitat berlin"

def test_normalizar_preserva_numeros():
    assert normalizar("CALCULO III") == "calculo iii"
    assert normalizar("FISICA 2") == "fisica 2"
