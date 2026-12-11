"""Fill technical slots while preserving all unrelated template package parts."""
from copy import deepcopy
from pathlib import Path
import subprocess
from zipfile import ZipFile, ZIP_DEFLATED
from lxml import etree as ET

ROOT = Path(__file__).resolve().parents[1]
REFERENCE = Path('C:/Users/74319/Downloads/Assignment2_Report_Template_CJLU2026 FINAL.docx')
OUTPUT = ROOT.parent / 'outputs/project2/Assignment2_Report_Technical_Draft.docx'
W = '{http://schemas.openxmlformats.org/wordprocessingml/2006/main}'

def text(el):
    return ''.join(t.text or '' for t in el.iter(W + 't'))

def set_paragraph(p, value, body=False):
    props = deepcopy(p.find(W + 'pPr'))
    old = p.find(W + 'r')
    run_props = deepcopy(old.find(W + 'rPr')) if old is not None else None
    for child in list(p):
        p.remove(child)
    if props is not None:
        p.append(props)
    r = ET.SubElement(p, W + 'r')
    if run_props is not None:
        if body:
            for tag in ['color', 'i', 'iCs']:
                for el in list(run_props.findall(W + tag)):
                    run_props.remove(el)
            color = ET.SubElement(run_props, W + 'color')
            color.set(W + 'val', '000000')
        r.append(run_props)
    for i, line in enumerate(value.split('\n')):
        if i:
            ET.SubElement(r, W + 'br')
        t = ET.SubElement(r, W + 't')
        t.set('{http://www.w3.org/XML/1998/namespace}space', 'preserve')
        t.text = line

def cell_value(cell, value):
    p = cell.find(W + 'p')
    for child in list(cell):
        if child.tag not in (W + 'tcPr', W + 'p'):
            cell.remove(child)
    ps = cell.findall(W + 'p')
    for extra in ps[1:]:
        cell.remove(extra)
    if p is None:
        p = ET.SubElement(cell, W + 'p')
    set_paragraph(p, value, True)

def rows(table, values):
    existing = table.findall(W + 'tr')
    sample = deepcopy(existing[1])
    for row in existing[1:]:
        table.remove(row)
    header_props = existing[0].find(W + 'trPr')
    if header_props is None:
        header_props = ET.SubElement(existing[0], W + 'trPr')
    ET.SubElement(header_props, W + 'tblHeader')
    for values_row in values:
        row = deepcopy(sample)
        props = row.find(W + 'trPr')
        if props is not None:
            for height in list(props.findall(W + 'trHeight')):
                props.remove(height)
        for cell, value in zip(row.findall(W + 'tc'), values_row):
            cell_value(cell, value)
        table.append(row)

def main():
    with ZipFile(REFERENCE) as src:
        root = ET.fromstring(src.read('word/document.xml'))
        body = root.find(W + 'body')
        paragraphs = body.findall(W + 'p')
        tables = body.findall(W + 'tbl')
        cover_values = ['Paper Knowledge Base Management System', '24',
                        'Shen Zhuyi 26366330', 'Yu Qihao 26375893',
                        'https://github.com/szy09876/paper-knowledge-base-project2']
        for row, value in zip(tables[0].findall(W + 'tr'), cover_values):
            cell_value(row.findall(W + 'tc')[1], value)
        remove = {6,7,8,9,10,11,12,15,16,17,19,20,26,27,29,30,35,36,38,40,41,42,45,46,48,50,54,55,58}
        for i in sorted(remove):
            body.remove(paragraphs[i])
        for i in (21,22,23,31,32,33):
            set_paragraph(paragraphs[i], '')
        set_paragraph(paragraphs[43], 'Combined verification: 53 JUnit 4 tests passed, with zero failures, errors or skipped tests. This includes 45 database/business/controller checks and 8 explicitly enabled desktop checks. See docs/VERIFICATION.md for commands and environment.')
        set_paragraph(paragraphs[37], 'The local .git directory preserves actual development history. All current commits use the configured account szy09876. No independent commits by a second member are claimed.')
        for prop in ('shd','pBdr'):
            ppr=paragraphs[37].find(W+'pPr')
            if ppr is not None:
                for item in list(ppr.findall(W+prop)):
                    ppr.remove(item)
        for r in paragraphs[37].findall(W+'r'):
            rp=r.find(W+'rPr')
            if rp is not None:
                for item in list(rp.findall(W+'i'))+list(rp.findall(W+'color')):
                    rp.remove(item)
        body.remove(tables[2])
        rows(tables[1], [
            ['1','Notes list showed shortened previews; full text required the edit dialog.','Read complete notes without changing them.','Added a separate wrapped read-only preview. GuiWorkflowTest checks selection; cd23017.'],
            ['2','Long storage errors exceeded the editor label width.','Read the entire error and retain the draft.','Bounded the HTML error width. GuiSmokeTest.longStorageErrorFitsEditorWidth failed before the fix and passed afterward; 6a0b3f2.'],
        ])
        rows(tables[3], [
            ['MVC','LibraryFrame, LibraryController, PaperService, domain records','View collects input; controller schedules work; service owns business rules.'],
            ['DAO','PaperDao, DerbyPaperDao, Database','JDBC and transactions remain outside GUI/service code.'],
            ['Observer','PaperTableModel, JTable','Table change events refresh the displayed rows.'],
        ])
        wanted = {'b52d2f0','ce64af7','1ef6f0d','ce6b58f','acf618c','71952a2','91e3f3b','cd23017','6a0b3f2','3bddfac','47be8de'}
        history = subprocess.check_output(['git','log','--reverse','--format=%h|%ad|%an|%s','--date=short'],cwd=ROOT,text=True,encoding='utf-8').splitlines()
        commits = [line.split('|',3) for line in history if line.split('|',1)[0] in wanted]
        rows(tables[4], commits)
        rows(tables[5], [
            ['1','DatabaseTest.createsAndReopensDatabase','Automatic schema and reopen','Normal: fresh installation and repeat startup.'],
            ['2','DatabaseTest.secondJvmCannotOpenLockedDatabase','Embedded ownership','Invalid: another JVM uses the same database.'],
            ['3','DerbyPaperDaoTest.rollsBackParentWhenChildFails','Aggregate transaction','Invalid: child write fails after parent insert.'],
            ['4','SearchTest.treatsWildcardCharactersAsLiterals','Literal search','Boundary: percent/underscore must not act as wildcards.'],
            ['5','PaperServiceTest.rejectsFutureYearWithoutWriting','Year validation','Invalid: future year must not create a record.'],
            ['6','ReadingWorkflowTest.cannotEditOrDeleteNoteThroughAnotherPaper','Note ownership','Invalid: note ID belongs to a different paper.'],
            ['7','LegacyImportTest.rollsBackWholeImportAndHistory','Import transaction','Invalid: late failure rolls back papers and history.'],
            ['8','LibraryControllerTest.ignoresSearchThatCompletesAfterNewerSearch','Request ordering','Boundary: old asynchronous query returns late.'],
            ['9','GuiSmokeTest.longStorageErrorFitsEditorWidth','Editor error layout','Boundary: long error text remains inside the editor.'],
        ])
        rows(tables[6], [['OpenAI Codex','Exact model version not recorded','Scope/design discussion, Java GUI/JDBC implementation, JUnit tests, implementation review, technical report draft.']])
        rows(tables[7], [
            ['1','Scope','Extend Project 1 to complete Project 2; user approved design.','Swing/Derby/JUnit architecture and reading workflow.','User approved the scope, written spec and plan.'],
            ['2','Database','Approved plan: implement Derby DAO and transaction tests.','Schema, prepared SQL, aggregate transactions.','Real Derby tests checked rollback, locks and reopen.'],
            ['3','GUI','Approved plan: build English Swing library and editors.','Asynchronous controller, forms and notes.','Review added full-note preview and wrapped errors.'],
            ['4','Testing','Approved plan: meaningful JUnit 4 and desktop checks.','Database, service, import and GUI tests.','Observed failing checks before implementation/fixes; passing results recorded.'],
            ['5','Report','Approved plan: prepare technical template slots.','Technical evidence, tests and commit records.','Personal sections 1.2/2.2 remain blank for students.'],
        ])
        rows(tables[8], [
            ['GUI screens and navigation','Scope approved','Yes','Codex implementation and review; students must evaluate their own usage.'],
            ['Database and DAO','Scope approved','Yes','Real Derby tests run by Codex; no separate student verification claimed.'],
            ['Business logic','Scope approved','Yes','Project 1 rules retained; reading and import rules added.'],
            ['Patterns / architecture','Design approved','Yes','MVC, DAO and Swing observer responsibilities.'],
            ['JUnit tests','Not independently authored','Yes','Actual automated test runs are recorded in VERIFICATION.md.'],
        ])
        rows(tables[9], [['Shen Zhuyi','26366330','Not yet confirmed','Not yet confirmed'],['Yu Qihao','26375893','Not yet confirmed','Not yet confirmed']])
        rows(tables[10], [['(1) How GenAI was used in this project','Not yet recorded'],['(2) Demonstration of system functionality','Not yet recorded'],['(3) Overview of the code structure','Not yet recorded'],['(4) One AI-generated defect, commit and regression test','Evidence available; video not yet recorded']])
        for index in (60,61,62,63,67):
            set_paragraph(paragraphs[index], text(paragraphs[index]).replace('☐','☑',1))
        OUTPUT.parent.mkdir(parents=True,exist_ok=True)
        with ZipFile(OUTPUT,'w',ZIP_DEFLATED) as out:
            for part in src.infolist():
                data = ET.tostring(root,xml_declaration=True,encoding='UTF-8',standalone=True) if part.filename=='word/document.xml' else src.read(part.filename)
                out.writestr(part,data)
    with ZipFile(REFERENCE) as src, ZipFile(OUTPUT) as final:
        for name in src.namelist():
            if name!='word/document.xml':
                assert src.read(name)==final.read(name),name
    print(OUTPUT)

if __name__=='__main__':
    main()
