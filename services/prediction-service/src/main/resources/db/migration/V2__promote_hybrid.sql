-- Le modele hybride (FAO-56 + boosting residuel) est servi par le worker
-- d'inference Python (artefacts OLV-3). Il doit etre PROMUE pour que le
-- resolveur le selectionne au lieu du repli FAO-56 pur.
UPDATE version_modele v
   SET statut = 'PROMUE',
       publie_le = now()
  FROM modele m
 WHERE m.id = v.modele_id
   AND m.code = 'hybrid-h7'
   AND v.version = '1.0.0'
   AND v.statut <> 'PROMUE';
