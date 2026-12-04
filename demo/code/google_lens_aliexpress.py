"""Compare Google Lens product results with and without an AliExpress text query.

Run from the repository root:
    python -m demo.code.google_lens_aliexpress /path/to/product-photo.jpg

The same local image is uploaded twice so the baseline and targeted searches can
be compared. Configure Google cookies/proxy in demo/code/config.py if needed.
"""

import argparse
import asyncio
from pathlib import Path

from PicImageSearch import GoogleLens, Network

from demo.code.config import GOOGLE_COOKIES, PROXIES, logger


async def search_products(image_path: Path, query: str | None) -> None:
    label = f"query={query!r}" if query else "query disabled (baseline)"
    logger.info(f"Starting Google Lens products search: {label}")

    async with Network(proxies=PROXIES, cookies=GOOGLE_COOKIES) as client:
        engine = GoogleLens(
            client=client,
            search_type="products",
            q=query,
        )
        response = await engine.search(file=image_path)

    logger.info(f"Results for {label}: {len(response.raw)}")
    for index, item in enumerate(response.raw, start=1):
        logger.info(f"{index}. {item.title}")
        logger.info(f"   Site: {item.site_name}")
        logger.info(f"   URL: {item.url}")


async def main() -> None:
    parser = argparse.ArgumentParser(
        description="Compare Google Lens product search with and without the AliExpress query."
    )
    parser.add_argument("image", type=Path, help="Path to a clear product photo")
    args = parser.parse_args()

    if not args.image.is_file():
        parser.error(f"Image file does not exist: {args.image}")

    image_path = args.image.resolve()
    logger.info("=== Baseline: image only ===")
    await search_products(image_path, query=None)

    logger.info("=== Experiment: image + AliExpress ===")
    await search_products(image_path, query="AliExpress")


if __name__ == "__main__":
    asyncio.run(main())
