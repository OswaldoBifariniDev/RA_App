const { test } = require('node:test');
const assert = require('node:assert/strict');
const { setTimeout: esperarTemporizador } = require('node:timers/promises');
const { crearServidor, leerConfiguracion, validarResultado, esDireccionPrivada } = require('./server');

const FOTO = { imagenBase64: Buffer.from([255, 216, 255, 0]).toString('base64'), mimeType: 'image/jpeg' };
const RESULTADO = {
    resumen: 'La imagen de prueba muestra una obstrucción visible.',
    acciones: ['Mantén libre la salida.', 'Avisa al responsable.', 'Permanece en un lugar seguro.']
};
const json = (valor, estado = 200) => new Response(JSON.stringify(valor), {
    status: estado, headers: { 'Content-Type': 'application/json' }
});
function proveedorFalso(registros = [], salida = RESULTADO) {
    return async (url, opciones) => {
        registros.push({ url: String(url), cuerpo: JSON.parse(opciones.body), cabeceras: opciones.headers });
        if (String(url).endsWith(':countTokens')) return json({ totalTokens: 500 });
        return json({
            candidates: [{ finishReason: 'STOP', content: { parts: [{ text: JSON.stringify(salida) }] } }],
            usageMetadata: { promptTokenCount: 500, candidatesTokenCount: 100, totalTokenCount: 600 }
        });
    };
}
async function abrir(t, entorno = {}, dependencias = {}) {
    const configuracion = leerConfiguracion({ GEMINI_API_KEY: 'clave-falsa-exclusiva-de-pruebas', ...entorno });
    const servidor = crearServidor(configuracion, { fetch: proveedorFalso(), esperar: async () => {}, ...dependencias });
    await new Promise(resolve => servidor.listen(0, '127.0.0.1', resolve));
    t.after(() => new Promise(resolve => servidor.close(resolve)));
    const url = 'http://127.0.0.1:' + servidor.address().port;
    return {
        consultar: (cuerpo = FOTO, cabeceras = {}) => fetch(url + '/api/analisis', {
            method: 'POST', headers: { 'Content-Type': 'application/json', ...cabeceras }, body: JSON.stringify(cuerpo)
        }),
        salud: () => fetch(url + '/health')
    };
}

test('devuelve resumen y acciones estructuradas sin exponer la clave', async t => {
    const registros = [];
    const cliente = await abrir(t, {}, { fetch: proveedorFalso(registros) });
    const respuesta = await cliente.consultar();
    assert.equal(respuesta.status, 200);
    const datos = await respuesta.json();
    assert.equal(datos.resumen, RESULTADO.resumen);
    assert.deepEqual(datos.acciones, RESULTADO.acciones);
    assert.equal(datos.tokensTotales, 600);
    assert.equal(JSON.stringify(datos).includes('clave-falsa'), false);
    assert.equal(registros.length, 2);
    assert.equal(registros[1].cuerpo.generationConfig.responseMimeType, 'application/json');
    assert.equal(registros[1].cuerpo.generationConfig.maxOutputTokens, 1024);
    assert.deepEqual(registros[1].cuerpo.generationConfig.responseJsonSchema.required, ['resumen', 'acciones']);
    const salud = await (await cliente.salud()).json();
    assert.equal(salud.version, 2);
    assert.equal(salud.configurado, true);
    assert.equal(JSON.stringify(salud).includes('clave-falsa'), false);
});

test('rechaza JSON incompleto del proveedor sin mostrar texto arbitrario', async t => {
    const cliente = await abrir(t, {}, { fetch: proveedorFalso([], { resumen: 'Prueba', acciones: ['Una sola acción.'] }) });
    const respuesta = await cliente.consultar();
    assert.equal(respuesta.status, 502);
    assert.deepEqual(Object.keys(await respuesta.json()), ['mensaje']);
    assert.throws(() => validarResultado({ resumen: ' ', acciones: RESULTADO.acciones }));
    assert.throws(() => validarResultado({ resumen: 'Prueba', acciones: [null, 'Dos', 'Tres'] }));
    assert.throws(() => validarResultado({ resumen: Array(36).fill('palabra').join(' '), acciones: RESULTADO.acciones }));
});

test('rechaza una foto inválida antes de consultar al proveedor', async t => {
    const registros = [];
    const cliente = await abrir(t, {}, { fetch: proveedorFalso(registros) });
    assert.equal((await cliente.consultar({ imagenBase64: 'dGV4dG8=', mimeType: 'image/jpeg' })).status, 400);
    assert.equal((await cliente.consultar(null)).status, 400);
    assert.equal((await cliente.consultar(FOTO, { 'Content-Type': 'text/plain' })).status, 415);
    assert.equal(registros.length, 0);
});

test('impide generar si la entrada excede el límite de tokens', async t => {
    const registros = [];
    const cliente = await abrir(t, {}, { fetch: async (url, opciones) => {
        registros.push(url);
        return json({ totalTokens: 2049 });
    } });
    assert.equal((await cliente.consultar()).status, 422);
    assert.equal(registros.length, 1);
    assert.match(registros[0], /countTokens$/);
});

test('la ausencia de clave en servidor produce error claro sin consultar Gemini', async t => {
    let consultas = 0;
    const cliente = await abrir(t, { GEMINI_API_KEY: '' }, { fetch: async () => { consultas++; } });
    assert.equal((await cliente.salud()).status, 503);
    assert.equal((await cliente.consultar()).status, 503);
    assert.equal(consultas, 0);
});

test('aplica cuota por minuto y la libera cuando cambia la ventana', async t => {
    let instante = 1000000;
    const registros = [];
    const cliente = await abrir(t, { ANALISIS_LIMITE_MINUTO: '1' }, { fetch: proveedorFalso(registros), ahora: () => instante });
    assert.equal((await cliente.consultar()).status, 200);
    assert.equal((await cliente.consultar()).status, 429);
    assert.equal(registros.length, 2);
    instante += 60000;
    assert.equal((await cliente.consultar()).status, 200);
});

test('la cuota diaria total no se evita usando usuarios distintos', async t => {
    let id = 0;
    const cliente = await abrir(t, { ANALISIS_LIMITE_TOTAL_DIA: '1' }, { verificarUsuario: async () => 'usuario:' + (++id) });
    assert.equal((await cliente.consultar()).status, 200);
    assert.equal((await cliente.consultar()).status, 429);
});

test('limita análisis simultáneos antes de llamar a Gemini otra vez', async t => {
    let liberar;
    let notificar;
    const enProveedor = new Promise(resolve => { notificar = resolve; });
    const bloqueo = new Promise(resolve => { liberar = resolve; });
    const cliente = await abrir(t, { ANALISIS_SIMULTANEOS: '1' }, { fetch: async (url, opciones) => {
        if (String(url).endsWith(':countTokens')) {
            notificar();
            await bloqueo;
            return json({ totalTokens: 50 });
        }
        return proveedorFalso()(url, opciones);
    } });
    const primera = cliente.consultar();
    await enProveedor;
    assert.equal((await cliente.consultar()).status, 429);
    liberar();
    assert.equal((await primera).status, 200);
});

test('no reintenta un timeout cuyo resultado en Gemini es incierto', async t => {
    let consultas = 0;
    const cliente = await abrir(t, {}, { fetch: async () => {
        consultas++;
        throw new Error('Timeout simulado sin datos privados');
    } });
    assert.equal((await cliente.consultar()).status, 503);
    assert.equal(consultas, 1);
});

test('solo usa modelo alternativo después de errores 500 o 503 explícitos', async t => {
    const registros = [];
    const cliente = await abrir(t, {}, { fetch: async (url, opciones) => {
        registros.push(String(url));
        if (String(url).includes('gemini-3.1-flash-lite')) return json({}, 503);
        return proveedorFalso()(url, opciones);
    } });
    const respuesta = await cliente.consultar();
    assert.equal(respuesta.status, 200);
    assert.equal((await respuesta.json()).modelo, 'gemini-3.5-flash');
    assert.equal(registros.length, 4);
    const sinReintento = [];
    const clienteAgotado = await abrir(t, {}, { fetch: async url => { sinReintento.push(url); return json({}, 429); } });
    assert.equal((await clienteAgotado.consultar()).status, 429);
    assert.equal(sinReintento.length, 1);
});

test('el acceso público requiere un verificador HTTPS configurado', () => {
    assert.throws(() => leerConfiguracion({ ANALISIS_MODO: 'publico' }), /verificación/);
    assert.throws(() => leerConfiguracion({ ANALISIS_MODO: 'publico', ANALISIS_AUTH_URL: 'http://ejemplo.test/sesion' }), /HTTPS/);
    assert.throws(() => leerConfiguracion({ ANALISIS_HOST: '0.0.0.0' }), /explícitamente/);
    assert.equal(leerConfiguracion({ ANALISIS_MODO: 'lan' }).host, '0.0.0.0');
    assert.equal(esDireccionPrivada('::ffff:192.168.1.20'), true);
    assert.equal(esDireccionPrivada('10.0.0.10'), true);
    assert.equal(esDireccionPrivada('8.8.8.8'), false);
});

test('un cliente público sin sesión o no autorizado no consume Gemini aunque haya UID', async t => {
    let llamadasGemini = 0;
    const cliente = await abrir(t, {
        ANALISIS_MODO: 'publico', ANALISIS_AUTH_URL: 'https://ejemplo.test/sesion'
    }, { fetch: async url => {
        if (String(url) === 'https://ejemplo.test/sesion') return json({ autorizado: false, usuario: { id: 'id-no-autorizado' } });
        llamadasGemini++;
        return json({});
    } });
    assert.equal((await cliente.consultar()).status, 401);
    assert.equal((await cliente.consultar(FOTO, { Authorization: 'Bearer sesion-falsa' })).status, 401);
    assert.equal(llamadasGemini, 0);
});

test('el servidor público verifica la sesión y usa el ID devuelto por autenticación', async t => {
    const registros = [];
    let verificaciones = 0;
    const cliente = await abrir(t, {
        ANALISIS_MODO: 'publico', ANALISIS_AUTH_URL: 'https://ejemplo.test/sesion', ANALISIS_LIMITE_MINUTO: '1'
    }, { fetch: async (url, opciones) => {
        if (String(url) === 'https://ejemplo.test/sesion') {
            verificaciones++;
            assert.ok(['Bearer sesion-falsa', 'Bearer otra-sesion'].includes(opciones.headers.Authorization));
            return json({ autorizado: true, usuario: { id: 'id-validado-en-servidor' } });
        }
        return proveedorFalso(registros)(url, opciones);
    } });
    assert.equal((await cliente.consultar(FOTO, { Authorization: 'Bearer sesion-falsa' })).status, 200);
    assert.equal((await cliente.consultar(FOTO, { Authorization: 'Bearer otra-sesion' })).status, 429);
    assert.equal(verificaciones, 2);
    assert.equal(registros.length, 2);
});

test('admite una verificación de sesión que tarda más de cinco segundos al despertar', { timeout: 12000 }, async t => {
    const registros = [];
    let verificaciones = 0;
    const cliente = await abrir(t, {
        ANALISIS_MODO: 'publico', ANALISIS_AUTH_URL: 'https://ejemplo.test/sesion'
    }, { fetch: async (url, opciones) => {
        if (String(url) === 'https://ejemplo.test/sesion') {
            verificaciones++;
            await esperarTemporizador(5500, undefined, { signal: opciones.signal });
            return json({ autorizado: true, usuario: { id: 'id-validado-al-despertar' } });
        }
        return proveedorFalso(registros)(url, opciones);
    } });
    const respuesta = await cliente.consultar(FOTO, { Authorization: 'Bearer sesion-validada' });
    assert.equal(respuesta.status, 200);
    assert.deepEqual((await respuesta.json()).acciones, RESULTADO.acciones);
    assert.equal(verificaciones, 1);
    assert.equal(registros.length, 2);
});

test('el contrato real autorizado sin UID admite análisis y limita la misma sesión', async t => {
    const registros = [];
    const cliente = await abrir(t, {
        ANALISIS_MODO: 'publico', ANALISIS_AUTH_URL: 'https://ejemplo.test/sesion', ANALISIS_LIMITE_MINUTO: '1'
    }, { fetch: async (url, opciones) => {
        if (String(url) === 'https://ejemplo.test/sesion') {
            assert.equal(opciones.headers.Authorization, 'Bearer sesion-validada-sin-uid');
            return json({ autorizado: true, mensaje: 'Sesión válida.' });
        }
        return proveedorFalso(registros)(url, opciones);
    } });
    const primera = await cliente.consultar(FOTO, { Authorization: 'Bearer sesion-validada-sin-uid' });
    assert.equal(primera.status, 200);
    assert.equal(JSON.stringify(await primera.json()).includes('sesion-validada-sin-uid'), false);
    assert.equal((await cliente.consultar(FOTO, { Authorization: 'Bearer sesion-validada-sin-uid' })).status, 429);
    assert.equal(registros.length, 2);
});

test('sesiones verificadas distintas no evitan la cuota total del servicio', async t => {
    const registros = [];
    const cliente = await abrir(t, {
        ANALISIS_MODO: 'publico', ANALISIS_AUTH_URL: 'https://ejemplo.test/sesion', ANALISIS_LIMITE_TOTAL_DIA: '1'
    }, { fetch: async (url, opciones) => {
        if (String(url) === 'https://ejemplo.test/sesion') return json({ autorizado: true });
        return proveedorFalso(registros)(url, opciones);
    } });
    assert.equal((await cliente.consultar(FOTO, { Authorization: 'Bearer primera-sesion' })).status, 200);
    assert.equal((await cliente.consultar(FOTO, { Authorization: 'Bearer segunda-sesion' })).status, 429);
    assert.equal(registros.length, 2);
});

test('una respuesta sin autorizado explícito no permite analizar aunque incluya UID', async t => {
    let llamadasGemini = 0;
    const cliente = await abrir(t, {
        ANALISIS_MODO: 'publico', ANALISIS_AUTH_URL: 'https://ejemplo.test/sesion'
    }, { fetch: async url => {
        if (String(url) === 'https://ejemplo.test/sesion') return json({ usuario: { id: 'id-sin-confirmacion' } });
        llamadasGemini++;
        return json({});
    } });
    assert.equal((await cliente.consultar(FOTO, { Authorization: 'Bearer sesion-falsa' })).status, 401);
    assert.equal(llamadasGemini, 0);
});
