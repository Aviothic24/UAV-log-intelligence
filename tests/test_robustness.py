import random, struct
from pathlib import Path
from uavlog.app_api import build
from uavlog.diag import Ctx, Ekf

BIN = Path(__file__).resolve().parents[1] / "testdata" / "test.BIN"

def test_damaged_logs_do_not_abort_import(tmp_path):
    original = BIN.read_bytes()
    rng = random.Random(1)
    path = tmp_path / "damaged.bin"
    for _ in range(400):
        data = bytearray(original)
        for _ in range(rng.randint(1, 40)):
            data[rng.randrange(len(data))] = rng.randrange(256)
        path.write_bytes(data)
        build(str(path))

def test_disabled_ekf_threshold_raises_no_ratio_findings():
    ctx = Ctx()
    ctx.p["FS_EKF_THRESH"] = 0.0
    module = Ekf(ctx)
    for i in range(100):
        module.feed("NKF4", {"TimeUS": i * 100000, "SV": 0.5, "SP": 0.5, "SH": 0.5, "SM": 0.5})
    result = module.finish()
    assert result["findings"] == []
    assert any("disabled" in text for text in result["limitations"])
