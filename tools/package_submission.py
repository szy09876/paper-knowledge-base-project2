"""Build a source/materials ZIP including a self-contained ordinary .git directory."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
import shutil

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT.parent/'outputs/project2'
ARCHIVE=OUT/'P24_26366330_26375893.zip'
REPORT=OUT/'Assignment2_Report_Technical_Draft.docx'

def included(relative):
    if relative.parts[0] in ('src','docs','tools'):
        return '__pycache__' not in relative.parts
    if relative.parts[0]=='.git':
        return not relative.name.endswith('.lock')
    return len(relative.parts)==1 and relative.name in ('pom.xml','README.md','.gitignore','run.bat')

def main():
    OUT.mkdir(parents=True,exist_ok=True)
    assert (ROOT/'.git').is_dir(),'Submission needs a real .git directory, not an external worktree pointer.'
    assert REPORT.is_file(),'Technical report draft is required.'
    with ZipFile(ARCHIVE,'w',ZIP_DEFLATED) as archive:
        for path in sorted(ROOT.rglob('*')):
            if path.is_symlink() or not path.is_file():
                continue
            relative=path.relative_to(ROOT)
            if included(relative):
                archive.write(path,'ProjectSource/'+relative.as_posix())
        archive.write(REPORT,'Report/Assignment2_Report_Technical_Draft.docx')
        archive.write(ROOT/'docs/SUBMISSION_STATUS.md','SUBMISSION_STATUS.md')
        video=OUT/'Assignment2_Demonstration.mp4'
        if video.is_file():
            archive.write(video,'Video/Assignment2_Demonstration.mp4')
    with ZipFile(ARCHIVE) as archive:
        names=set(archive.namelist())
        for name in ('ProjectSource/pom.xml','ProjectSource/src/main/java/Main.java','ProjectSource/.git/HEAD','ProjectSource/.git/config','Report/Assignment2_Report_Technical_Draft.docx','SUBMISSION_STATUS.md'):
            assert name in names,name
        assert archive.testzip() is None
        assert not any('/target/' in n or '/data/' in n or '/work/' in n for n in names)
        (OUT/'ARCHIVE_MANIFEST.txt').write_text('\n'.join(sorted(names))+'\n',encoding='utf-8')
    jar=ROOT/'target/paper-knowledge-base-2.0.0.jar'
    if jar.exists():
        shutil.copy2(jar,OUT/jar.name)
    print(ARCHIVE)
    print(f'ARCHIVE_OK: {len(names)} files, {ARCHIVE.stat().st_size} bytes')
    print('Human deliverables remain listed in SUBMISSION_STATUS.md.')

if __name__=='__main__':
    main()
