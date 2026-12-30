"""Creates a small library of invented titles, so screenshots never contain real artwork."""
import colorsys
import pathlib
import random
import subprocess
import sys
from xml.sax.saxutils import escape

from PIL import Image, ImageDraw, ImageFilter, ImageFont

FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
MOVIES = [
    ("Harbor Lights", 2021, "Drama"), ("The Paper Comet", 2019, "Animation"), ("Night Ferry", 2023, "Thriller"),
    ("Salt and Cedar", 2016, "Drama"), ("Orbit Nine", 2024, "Science Fiction"), ("A Quiet Alibi", 2012, "Crime"),
    ("Low Tide", 2018, "Comedy"), ("The Glass Orchard", 2022, "Fantasy"), ("Second Sunrise", 2020, "Romance"),
    ("Iron Meridian", 2015, "Action"), ("Letters to Vega", 2017, "Drama"), ("The Long Weekend of Mr. Abernathy", 2014, "Comedy"),
]
SHOWS = [("Northbound", 2022, "Drama"), ("Station Eleven Oh Five", 2020, "Mystery"), ("Fold", 2023, "Science Fiction")]
STUDIOS = ["Lantern Pictures", "Northlight", "Paper Boat Films", "Quarry Road"]
PLOT = "An invented story for screenshots. It runs long enough to wrap over a few lines, so the page shows how it handles a longer description."


def art(path, title, size, seed, text=True):
    """Draws soft colored shapes, with the title on posters."""
    rng = random.Random(seed)
    width, height = size
    hue = rng.random()

    def color(offset, saturation, value):
        return tuple(int(c * 255) for c in colorsys.hsv_to_rgb((hue + offset) % 1, saturation, value))

    image = Image.new("RGB", size, color(0, .65, .28))
    draw = ImageDraw.Draw(image)
    for index in range(7):
        x, y, r = rng.randrange(width), rng.randrange(height), rng.randrange(height // 6, height // 2)
        draw.ellipse((x - r, y - r, x + r, y + r), fill=color(rng.uniform(-.12, .12), .6, .3 + index * .08))
    image = image.filter(ImageFilter.GaussianBlur(height // 28))
    if text:
        draw = ImageDraw.Draw(image)
        font = ImageFont.truetype(FONT, width // 9)
        lines = [""]
        for word in title.split():
            joined = f"{lines[-1]} {word}".strip()
            if draw.textlength(joined, font=font) > width * .84:
                lines.append(word)
            else:
                lines[-1] = joined
        draw.multiline_text((width * .08, height * .92), "\n".join(lines).strip(), font=font, fill="white", anchor="ld")
    image.save(path, quality=88)


def logo(path, title):
    """Draws the title on a transparent background, like the logos of real titles."""
    font = ImageFont.truetype(FONT, 90)
    left, top, right, bottom = font.getbbox(title.upper())
    image = Image.new("RGBA", (right - left + 20, bottom - top + 20))
    ImageDraw.Draw(image).text((10 - left, 10 - top), title.upper(), font=font, fill="white")
    image.save(path)


def nfo(path, kind, **fields):
    body = "".join(f"<{key}>{escape(str(value))}</{key}>" for key, value in fields.items())
    path.write_text(f'<?xml version="1.0" encoding="utf-8"?>\n<{kind}>{body}<lockdata>true</lockdata></{kind}>\n')


def main(root):
    root.mkdir(parents=True, exist_ok=True)
    clip = root / "clip.mkv"
    subprocess.run([
        "ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "color=c=0x203040:s=640x360:r=5:d=600",
        "-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo", "-shortest", "-c:v", "libx264", "-preset", "ultrafast", "-c:a", "aac", str(clip),
    ], check=True)

    for index, (title, year, genre) in enumerate(MOVIES):
        folder = root / "movies" / f"{title} ({year})"
        folder.mkdir(parents=True, exist_ok=True)
        (folder / f"{title} ({year}).mkv").write_bytes(clip.read_bytes())
        nfo(folder / "movie.nfo", "movie", title=title, year=year, premiered=f"{year}-05-0{index % 9 + 1}", plot=PLOT, genre=genre, studio=STUDIOS[index % 4],
            mpaa=["PG", "PG-13", "R"][index % 3], rating=round(6 + index % 4 * .7, 1), criticrating=60 + index * 3)
        art(folder / "poster.jpg", title, (600, 900), title)
        art(folder / "backdrop.jpg", title, (1920, 1080), title, text=False)
        if index % 2:
            logo(folder / "logo.png", title)

    for title, year, genre in SHOWS:
        folder = root / "shows" / f"{title} ({year})"
        folder.mkdir(parents=True, exist_ok=True)
        nfo(folder / "tvshow.nfo", "tvshow", title=title, year=year, premiered=f"{year}-01-05", plot=PLOT, genre=genre, studio="Channel Fictional", mpaa="TV-14", rating=8.1)
        art(folder / "poster.jpg", title, (600, 900), title)
        art(folder / "backdrop.jpg", title, (1920, 1080), title, text=False)
        for season in (1, 2):
            season_folder = folder / f"Season {season:02}"
            season_folder.mkdir(exist_ok=True)
            art(season_folder / "poster.jpg", f"Season {season}", (600, 900), f"{title}{season}")
            for episode in range(1, 5):
                name = f"{title} S{season:02}E{episode:02}"
                (season_folder / f"{name}.mkv").write_bytes(clip.read_bytes())
                nfo(season_folder / f"{name}.nfo", "episodedetails", title=f"Chapter {episode}", season=season, episode=episode,
                    aired=f"{year + season - 1}-01-{episode * 7:02}", plot=PLOT)
                art(season_folder / f"{name}-thumb.jpg", name, (960, 540), name, text=False)
    clip.unlink()


main(pathlib.Path(sys.argv[1]))
