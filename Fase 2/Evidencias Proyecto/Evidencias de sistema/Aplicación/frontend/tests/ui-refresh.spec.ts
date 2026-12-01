import { test, expect, type Page } from '@playwright/test';
import { fixtureLogin, isolateApi } from './auth-helpers';
test.beforeEach(async ({ page }) => isolateApi(page));

// Cada rol, una sección que no es el inicio, y el ícono esperado en la barra lateral.
const roles = [
  { name: 'Administrador', path: 'admin', other: 'usuarios', icon: 'lucide-shield-check' },
  { name: 'Furgonista', path: 'furgonista', other: 'documentos', icon: 'lucide-bus-front' },
  { name: 'Apoderado', path: 'apoderado', other: 'contratos', icon: 'lucide-user-round' },
  { name: 'Colegio', path: 'colegio', other: 'perfil', icon: 'lucide-graduation-cap' },
] as const;

const homeHeading = (path: string) =>
  path === 'colegio' ? /Tu institución, más conectada/ : /^Hola, .+/;

for (const role of roles) {
  test(`${role.name}: el botón Inicio vuelve al saludo`, async ({ page }) => {
    await fixtureLogin(page, role.name);
    const home = page.getByRole('link', { name: 'Inicio', exact: true });
    await expect(home).toHaveAttribute('aria-current', 'page');

    await page.goto(`/${role.path}/${role.other}`);
    await expect(page.getByRole('heading', { level: 1 })).not.toHaveText(homeHeading(role.path));
    await expect(home).not.toHaveAttribute('aria-current', 'page');

    await home.click();
    await expect(page).toHaveURL(`/${role.path}`);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(homeHeading(role.path));
    await expect(home).toHaveAttribute('aria-current', 'page');
  });

  test(`${role.name}: la miga "Mi espacio" también lleva al inicio`, async ({ page }) => {
    await fixtureLogin(page, role.name);
    await page.goto(`/${role.path}/notificaciones`);
    await page.locator('.breadcrumb').getByRole('link', { name: 'Mi espacio' }).click();
    await expect(page).toHaveURL(`/${role.path}`);
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(homeHeading(role.path));
  });

  test(`${role.name}: ícono de rol correcto y sin flecha de menú falsa`, async ({ page }) => {
    await fixtureLogin(page, role.name);
    const label = page.locator('.workspace-label');
    await expect(label).toContainText(role.name);
    await expect(label.locator(`svg.${role.icon}`)).toHaveCount(1);
    await expect(label.locator('svg.lucide-chevron-down')).toHaveCount(0);
  });
}

test('la fecha se muestra como "Jueves, 19 de noviembre"', async ({ page }) => {
  await fixtureLogin(page, 'Administrador');
  const text = (await page.locator('.today').innerText()).trim();
  expect(text).toMatch(/^[A-ZÁÉÍÓÚ][a-záéíóú]+, \d{1,2} de [a-záéíóú]+$/);
});

test('fuentes nuevas cargadas en texto y títulos', async ({ page }) => {
  await page.goto('/');
  await page.evaluate(() => document.fonts.ready);
  const fonts = await page.evaluate(() => ({
    body: getComputedStyle(document.body).fontFamily,
    h1: getComputedStyle(document.querySelector('h1')!).fontFamily,
    loaded: [...document.fonts].filter((f) => f.status === 'loaded').map((f) => f.family),
  }));
  expect(fonts.body).toMatch(/Plus Jakarta Sans/);
  expect(fonts.body).not.toMatch(/^Arial/);
  expect(fonts.h1).toMatch(/Bricolage Grotesque/);
  expect(fonts.loaded.join(' ')).toMatch(/Plus Jakarta Sans/);
  expect(fonts.loaded.join(' ')).toMatch(/Bricolage Grotesque/);
});

async function smallestText(page: Page) {
  return page.evaluate(() => {
    let min = { size: Infinity, text: '' };
    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    while (walker.nextNode()) {
      const node = walker.currentNode;
      const el = node.parentElement;
      if (!node.textContent?.trim() || !el || !el.checkVisibility()) continue;
      if (el.closest('.gm-style, gmp-place-autocomplete, nextjs-portal')) continue; // Google Maps / overlay de Next
      const size = parseFloat(getComputedStyle(el).fontSize);
      if (size < min.size) min = { size, text: node.textContent.trim().slice(0, 40) };
    }
    return min;
  });
}

test('ningún texto visible menor a 11px', async ({ page }) => {
  await page.goto('/');
  expect((await smallestText(page)).size).toBeGreaterThanOrEqual(11);
  for (const role of roles) {
    await page.evaluate(() => sessionStorage.clear());
    await fixtureLogin(page, role.name);
    for (const section of ['', role.other]) {
      await page.goto(`/${role.path}${section ? '/' + section : ''}`);
      await page.getByRole('heading', { level: 1 }).waitFor();
      const min = await smallestText(page);
      expect(min.size, `${role.path}/${section}: "${min.text}"`).toBeGreaterThanOrEqual(11);
    }
  }
});

async function expectEyeAligned(page: Page) {
  const wrap = page.locator('.auth-password');
  const input = (await wrap.locator('input').boundingBox())!;
  const eye = (await wrap.getByRole('button').boundingBox())!;
  const center = (b: { y: number; height: number }) => b.y + b.height / 2;
  expect(Math.abs(center(input) - center(eye))).toBeLessThanOrEqual(2);
  expect(eye.x + eye.width).toBeLessThanOrEqual(input.x + input.width);
}

test('el ojo de la contraseña queda centrado dentro del campo y funciona', async ({ page }) => {
  await page.goto('/');
  await expectEyeAligned(page);
  const password = page.getByLabel('Contraseña', { exact: true });
  await expect(password).toHaveAttribute('type', 'password');
  await page.getByRole('button', { name: 'Mostrar contraseña' }).click();
  await expect(password).toHaveAttribute('type', 'text');
  await page.getByRole('button', { name: 'Crear cuenta', exact: true }).click();
  await expectEyeAligned(page);
});

test('favicon disponible (sin 404)', async ({ page, request }) => {
  await page.goto('/');
  const href = await page.locator('link[rel="icon"]').first().getAttribute('href');
  expect(href).toBeTruthy();
  const response = await request.get(href!);
  expect(response.status()).toBe(200);
  expect(response.headers()['content-type']).toContain('svg');
});

test('textos sin "(s)" ni "1 <plural>"', async ({ page }) => {
  const bad = /\(s\)|\b1 (perfiles|pendientes|pagos|instituciones|furgonistas|ubicadas)\b/;
  for (const role of roles) {
    await page.goto('/');
    await page.evaluate(() => sessionStorage.clear());
    await fixtureLogin(page, role.name);
    const sections = { admin: ['', 'pagos'], furgonista: ['', 'pagos', 'cotizaciones'], apoderado: ['', 'pagos'], colegio: [''] }[role.path];
    for (const section of sections) {
      await page.goto(`/${role.path}${section ? '/' + section : ''}`);
      await page.getByRole('heading', { level: 1 }).waitFor();
      await page.waitForLoadState('networkidle');
      const text = await page.locator('main').innerText();
      expect(text.match(bad)?.[0], `${role.path}/${section}`).toBeUndefined();
    }
  }
});

test.describe('móvil', () => {
  test.use({ viewport: { width: 390, height: 844 } });
  for (const role of roles) {
    test(`${role.name}: Inicio visible como ícono y sin desborde horizontal`, async ({ page }) => {
      await fixtureLogin(page, role.name);
      await page.goto(`/${role.path}/${role.other}`);
      const home = page.getByRole('link', { name: 'Inicio', exact: true });
      await expect(home).toBeVisible();
      await expect(home.locator('span')).toBeHidden();
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - window.innerWidth,
      );
      expect(overflow).toBeLessThanOrEqual(0);
      await home.click();
      await expect(page).toHaveURL(`/${role.path}`);
    });
  }
});
