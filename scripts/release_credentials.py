# SPDX-License-Identifier: MPL-2.0
"""Read an optional generic credential from Windows Credential Manager."""

import ctypes
import os
from ctypes import wintypes


def read_credential(target):
    if os.name != "nt":
        return None

    class Credential(ctypes.Structure):
        _fields_ = [
            ("flags", wintypes.DWORD), ("type", wintypes.DWORD),
            ("target", wintypes.LPWSTR), ("comment", wintypes.LPWSTR),
            ("last_written", wintypes.FILETIME), ("size", wintypes.DWORD),
            ("blob", ctypes.POINTER(ctypes.c_ubyte)),
        ]

    api = ctypes.WinDLL("Advapi32", use_last_error=True)
    pointer_type = ctypes.POINTER(Credential)
    api.CredReadW.argtypes = (wintypes.LPCWSTR, wintypes.DWORD, wintypes.DWORD,
                              ctypes.POINTER(pointer_type))
    api.CredReadW.restype = wintypes.BOOL
    api.CredFree.argtypes = (ctypes.c_void_p,)
    api.CredFree.restype = None
    pointer = pointer_type()
    if not api.CredReadW(target, 1, 0, ctypes.byref(pointer)):
        if ctypes.get_last_error() == 1168:  # ERROR_NOT_FOUND
            return None
        raise RuntimeError("无法读取 Windows 凭据管理器中的发布凭据")
    try:
        entry = pointer.contents
        if not entry.size:
            return None
        try:
            return ctypes.string_at(entry.blob, entry.size).decode("utf-16-le").rstrip("\0") or None
        except UnicodeError:
            raise RuntimeError("发布凭据请通过 Windows 凭据管理器以普通凭据创建") from None
    finally:
        api.CredFree(pointer)
