'use strict';
const [major, minor] = process.versions.node.split('.').map(Number);
if (major < 22 || (major === 22 && minor < 12)) {
  throw new Error('Se requiere Node.js >=22.12 para las pruebas.');
}
if (!process.env.ZAP_HOME) {
  throw new Error('Configurar ZAP_HOME con la instalacion de OWASP ZAP del usuario Jenkins.');
}
console.log('Node compatible; ZAP_HOME configurado. Chrome debe estar instalado para Selenium.');
