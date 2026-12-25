/**
 * Public product identity. The server is the source of truth (`/api/config` → `brand`), so the domain can
 * change without a new frontend build. These values are only the offline fallback.
 */
export interface Brand {
  name: string;
  domain: string;
  tagline: string;
  contactEmail: string;
}

export const FALLBACK_BRAND: Brand = {
  name: 'NQIYA',
  domain: 'nqiya.ma',
  tagline: 'Repère un dépôt. Nettoie ensemble. Passe au niveau.',
  contactEmail: 'contact@nqiya.ma',
};

/** Absolute URL for a public path, built from the configured domain (never hard-coded). */
export function shareUrl(brand: Brand, path = '/'): string {
  const clean = path.startsWith('/') ? path : `/${path}`;
  return `https://${brand.domain}${clean}`;
}

/** Web Share API with a clipboard fallback. Resolves true when the link was shared or copied. */
export async function shareLink(brand: Brand, path: string, text: string): Promise<boolean> {
  const url = shareUrl(brand, path);
  try {
    if (navigator.share) {
      await navigator.share({ title: brand.name, text, url });
      return true;
    }
    await navigator.clipboard.writeText(url);
    return true;
  } catch {
    return false;
  }
}
