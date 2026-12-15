'use strict';
const [major, minor] = process.versions.node.split('.').map(Number);
if (major < 22 || (major === 22 && minor < 12)) {
  throw new Error('Se requiere Node.js >=22.12 para las pruebas.');
}
if (!process.env.ZAP_HOME) {
  console.warn('Falta ZAP_HOME: la etapa ZAP fallara; las pruebas funcionales pueden ejecutarse primero.');
}
console.log('Node compatible. Chrome debe estar instalado para Selenium.');
