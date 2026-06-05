"""
Normalización de texto para búsqueda difusa y comparación semántica.
Elimina tildes, convierte a minúsculas, limpia caracteres especiales.
"""
import unicodedata
import re


def normalizar(texto: str | None) -> str:
    """Normaliza texto: minúsculas, sin tildes, sin caracteres especiales."""
    if not texto:
        return ""
    # Convertir a minúsculas
    texto = texto.lower().strip()
    # Descomponer caracteres unicode (separa letra de tilde)
    texto = unicodedata.normalize('NFD', texto)
    # Eliminar marcas diacríticas (tildes, cedillas, etc.)
    texto = ''.join(c for c in texto if unicodedata.category(c) != 'Mn')
    # Reemplazar caracteres no alfanuméricos (excepto espacios) por espacio
    texto = re.sub(r'[^a-z0-9\s]', ' ', texto)
    # Colapsar espacios múltiples
    texto = re.sub(r'\s+', ' ', texto).strip()
    return texto


def normalizar_universidad(nombre: str | None) -> str:
    """Alias semántico de normalizar para nombres de universidad."""
    return normalizar(nombre)
