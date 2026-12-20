"""Fetch the third-party JARs used to compile optional integrations."""

import hashlib
from pathlib import Path
from urllib.request import Request, urlopen


LIBRARIES = {
    "voicechat-api-2.6.27.jar": (
        "https://maven.maxhenkel.de/repository/public/de/maxhenkel/voicechat/voicechat-api/2.6.27/voicechat-api-2.6.27.jar",
        "d827114efa4913c2727e8ec92ef4b1473a93a47452f5b05a72e6a3cbacda22ed",
    ),
    "emotecraft-for-MC1.21.1-2.4.12-neoforge.jar": (
        "https://cdn.modrinth.com/data/pZ2wrerK/versions/fu6N0NgM/emotecraft-for-MC1.21.1-2.4.12-neoforge.jar",
        "8cff63e900acd55bb39d41978cc2a70a974e326e2038c30ff20ccfde4c953a43",
    ),
    "player-animation-lib-forge-2.0.1+1.21.1.jar": (
        "https://maven.kosmx.dev/dev/kosmx/player-anim/player-animation-lib-forge/2.0.1%2B1.21.1/"
        "player-animation-lib-forge-2.0.1%2B1.21.1.jar",
        "15ef231ca57ad2a237a3760dd9aa17b34926fc6e8bf07564434969534c70aa3e",
    ),
    "yet_another_config_lib_v3-3.8.2+1.21.1-neoforge.jar": (
        "https://cdn.modrinth.com/data/1eAoo2KR/versions/7TVdVtxF/yet_another_config_lib_v3-3.8.2%2B1.21.1-neoforge.jar",
        "b5c30321b46cfaa521645a04aff89d2804d8167a25bb23ad4b1ae8da73093a2f",
    ),
    "neoorigins-2.2.45+1.21.1.jar": (
        "https://cdn.modrinth.com/data/RUtQ9kfe/versions/Nay3yhHZ/neoorigins-2.2.45%2B1.21.1.jar",
        "0b18d78d664cf5863b199a617af2a1afa6383a451df2194320c69bf390b0ba61",
    ),
}


def main():
    directory = Path(__file__).resolve().parents[1] / "libs"
    directory.mkdir(exist_ok=True)
    for name, (url, checksum) in LIBRARIES.items():
        target = directory / name
        if target.exists():
            if hashlib.sha256(target.read_bytes()).hexdigest() != checksum:
                raise SystemExit(f"Existing file has a different checksum. Move it before retrying: {target}")
            print(f"Verified {name}")
            continue

        request = Request(url, headers={"User-Agent": "spectronomy/LivingLobby developer setup"})
        with urlopen(request, timeout=30) as response:
            data = response.read()
        if hashlib.sha256(data).hexdigest() != checksum:
            raise SystemExit(f"Download checksum did not match: {name}")
        with target.open("xb") as output:
            output.write(data)
        print(f"Downloaded {name}")


if __name__ == "__main__":
    main()
