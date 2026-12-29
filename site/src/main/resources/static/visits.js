// Only for the private page with the numbers. seen.js reads it: from now on this browser is not counted
localStorage.setItem('not-counted', 'yes');
document.getElementById('mine').textContent = 'Le visite di questo browser non sono contate, perché hai aperto questa pagina. Aprila una volta anche negli altri browser che usi, telefono compreso.';
