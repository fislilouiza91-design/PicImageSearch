"""Search Google Lens for products using an image and the AliExpress query.

Run from the repository root:
    python -m demo.code.google_lens_aliexpress /path/to/product-photo.jpg

Every request uploads the image together with the AliExpress query. The script
does not perform an image-only baseline search.
"""

import argparse
import asyncio
from pathlib import Path

from PicImageSearch import GoogleLens, Network

from demo.code.config import GOOGLE_COOKIES, PROXIES, logger


async def main() -> None:
    parser = argparse.ArgumentParser(
        description="Search Google Lens for AliExpress products using a product photo."
    )
    parser.add_argument("image", type=Path, help="Path to a clear product photo")
    args = parser.parse_args()

    if not args.image.is_file():
        parser.error(f"Image file does not exist: {args.image}")

    async with Network(proxies=PROXIES, cookies=GOOGLE_COOKIES) as client:
        engine = GoogleLens(
            client=client,
            search_type="products",
            q="AliExpress",
        )
        response = await engine.search(file=args.image.resolve())

    logger.info(f"Google Lens returned {len(response.raw)} product results")
    for index, item in enumerate(response.raw, start=1):
        logger.info(f"{index}. {item.title}")
        logger.info(f"   Site: {item.site_name}")
        logger.info(f"   URL: {item.url}")


if __name__ == "__main__":
    asyncio.run(main())
